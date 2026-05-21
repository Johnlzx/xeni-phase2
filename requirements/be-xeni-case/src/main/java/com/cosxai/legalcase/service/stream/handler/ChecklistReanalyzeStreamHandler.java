package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.client.storage.dto.DocumentDetailsRequest;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.SectionEvidence;
import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.FileAttachmentDTO;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.enums.DocumentAnalysisStatus;
import com.cosxai.legalcase.enums.SectionStatus;
import com.cosxai.legalcase.repository.CaseChecklistRepository;
import com.cosxai.legalcase.repository.SectionEvidenceRepository;
import com.cosxai.legalcase.service.AssessmentService;
import com.cosxai.legalcase.service.ChecklistService;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.GroupBatchProcessingService;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.cosxai.legalcase.service.stream.ConversationConstants.*;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createSseEvent;

/**
 * SSE stream handler for re-analyzing documents within a specific checklist section.
 * Removes STALE (unlinked) document references, then triggers real OCR processing for
 * PENDING documents, and recalculates section and overall completion.
 */
@Component
@Order(31)
@RequiredArgsConstructor
@Slf4j
public class ChecklistReanalyzeStreamHandler implements ConversationStreamHandler {

    private final ChecklistService checklistService;

    private final AssessmentService assessmentService;

    private final CaseChecklistRepository checklistRepository;

    private final SectionEvidenceRepository evidenceRepository;

    private final DocumentPageService documentPageService;

    private final StorageClient storageClient;

    private final ConversationStreamSupport support;

    private final GroupBatchProcessingService groupBatchProcessingService;

    @Override
    public boolean supports(String messageType) {
        return ConversationMessageType.CHECKLIST_REANALYZE.getValue().equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        var target = extractTarget(request);

        if ("assessment".equals(target)) {
            log.info("Starting assessment reanalyze stream for case: {}", caseId);
            support.runAsync(() -> processAssessmentReanalyze(sink, caseId));
            return;
        }

        var sectionKey = extractSectionKey(request);
        if (sectionKey == null || sectionKey.isBlank()) {
            sink.next(createSseEvent(EVENT_ERROR, Map.of(FIELD_ERROR, "sectionKey is required in metadata")));
            sink.complete();
            return;
        }

        log.info("Starting checklist reanalyze stream for case: {}, section: {}", caseId, sectionKey);
        support.runAsync(() -> processReanalyzeStream(sink, caseId, sectionKey));
    }

    private void processReanalyzeStream(FluxSink<String> sink, String caseId, String sectionKey) {
        try {
            // 1. Stream connected
            support.emit(sink, EVENT_STREAM_CONNECTED, Map.of(FIELD_CASE_ID, caseId, "sectionKey", sectionKey, "type",
                    "checklist-reanalyze", FIELD_TIMESTAMP, System.currentTimeMillis()));

            // 2. Get section's PENDING + STALE evidence
            var checklist = checklistRepository.findByCaseId(caseId).orElse(null);
            if (checklist == null) {
                support.emitError(sink, EVENT_ERROR, "No checklist found for case " + caseId);
                sink.complete();
                return;
            }

            var section = checklist.getSections()
                .stream()
                .filter(s -> s.getSectionKey().equals(sectionKey))
                .findFirst()
                .orElse(null);

            if (section == null) {
                support.emitError(sink, EVENT_ERROR, "Section " + sectionKey + " not found");
                sink.complete();
                return;
            }

            // 3. Remove STALE evidence (unlinked documents)
            var staleDocs = section.getEvidence()
                .stream()
                .filter(ev -> ev.getAnalysisStatus() == DocumentAnalysisStatus.STALE)
                .toList();
            if (!staleDocs.isEmpty()) {
                for (var staleEv : staleDocs) {
                    section.removeEvidence(staleEv);
                }
                checklistRepository.save(checklist);
                log.info("Removed {} stale document references from section {} of case {}", staleDocs.size(),
                        sectionKey, caseId);
                support.emit(sink, "checklist_stale_removed", Map.of("sectionKey", sectionKey, "removedCount",
                        staleDocs.size(), FIELD_TIMESTAMP, System.currentTimeMillis()));
            }

            // 4. Clear section's profile data before reanalysis to remove orphaned data
            checklistService.clearSectionProfileData(caseId, section.getMolecules());

            // 5. Collect PENDING and ANALYZED documents for reanalysis
            var reanalyzableDocs = section.getEvidence()
                .stream()
                .filter(ev -> ev.getAnalysisStatus() == DocumentAnalysisStatus.PENDING
                        || ev.getAnalysisStatus() == DocumentAnalysisStatus.ANALYZED)
                .toList();
            var groupIds = reanalyzableDocs.stream().map(SectionEvidence::getDocumentId).toList();

            // 6. Set ANALYZING status + trigger real OCR processing + profile
            // consolidation
            if (!groupIds.isEmpty()) {
                checklistService.setSectionAnalyzingStatus(caseId, sectionKey);
                support.emit(sink, "checklist_section_updated", Map.of("sectionKey", sectionKey, FIELD_STATUS,
                        SectionStatus.ANALYZING.name(), FIELD_TIMESTAMP, System.currentTimeMillis()));

                support.emit(sink, "checklist_processing_started",
                        Map.of("sectionKey", sectionKey, "groupCount", groupIds.size(), FIELD_STATUS,
                                SectionStatus.ANALYZING.name(), FIELD_TIMESTAMP, System.currentTimeMillis()));

                groupBatchProcessingService.processAndConsolidate(caseId, groupIds, sink, "checklist-reanalyze",
                        section.getMolecules());

                log.info("OCR processing and consolidation completed for {} groups in section {} of case {}",
                        groupIds.size(), sectionKey, caseId);
            }

            // 7. Mark refs as ANALYZED + emit events + update section completion
            checklistService.markSectionRefsAnalyzed(caseId, sectionKey);
            checklistService.updateSectionCompletion(caseId, sectionKey);

            // Emit analyzed events for processed documents
            checklist = checklistRepository.findByCaseId(caseId).orElse(checklist);
            section = checklist.getSections()
                .stream()
                .filter(s -> s.getSectionKey().equals(sectionKey))
                .findFirst()
                .orElse(section);
            for (var ev : section.getEvidence()) {
                if (ev.getAnalysisStatus() == DocumentAnalysisStatus.ANALYZED) {
                    support.emit(sink, "checklist_document_analyzed",
                            Map.of("sectionKey", sectionKey, "documentId", ev.getDocumentId(), "documentName",
                                    ev.getDocumentName() != null ? ev.getDocumentName() : "", "analysisStatus",
                                    DocumentAnalysisStatus.ANALYZED.name(), FIELD_TIMESTAMP,
                                    System.currentTimeMillis()));
                }
            }

            var sectionStatus = section.getCompletedFields() == 0 ? SectionStatus.NOT_STARTED
                    : section.getCompletedFields() >= section.getTotalFields() ? SectionStatus.COMPLETE
                            : SectionStatus.IN_PROGRESS;
            support.emit(sink, "checklist_section_updated",
                    Map.of("sectionKey", sectionKey, "completionPercentage", section.getCompletionPercentage(),
                            "completedFields", section.getCompletedFields(), "totalFields", section.getTotalFields(),
                            FIELD_STATUS, sectionStatus.name(), FIELD_TIMESTAMP, System.currentTimeMillis()));

            // 8. Update overall completion
            checklistService.updateOverallCompletion(caseId);
            checklist = checklistRepository.findByCaseId(caseId).orElse(checklist);

            support.emit(sink, "checklist_overall_updated",
                    Map.of("overallCompletion", checklist.getOverallCompletion(), FIELD_STATUS,
                            checklist.getStatus().name(), FIELD_TIMESTAMP, System.currentTimeMillis()));

            // 9. Complete
            support.emit(sink, "checklist_reanalyze_complete",
                    Map.of("sectionKey", sectionKey, "analyzedDocuments", groupIds.size(), "completionPercentage",
                            section.getCompletionPercentage(), FIELD_TIMESTAMP, System.currentTimeMillis()));

            sink.complete();
            log.info("Checklist reanalyze stream completed for case: {}, section: {}", caseId, sectionKey);
        }
        catch (Exception e) {
            log.error("Error in checklist reanalyze stream for case: {}, section: {}", caseId, sectionKey, e);
            sink.next(
                    createSseEvent(EVENT_ERROR, Map.of(FIELD_ERROR, "Reanalyze processing failed: " + e.getMessage())));
            sink.complete();
        }
    }

    private void processAssessmentReanalyze(FluxSink<String> sink, String caseId) {
        try {
            // 1. Stream connected
            support.emit(sink, EVENT_STREAM_CONNECTED, Map.of(FIELD_CASE_ID, caseId, "target", "assessment", "type",
                    "assessment-reanalyze", FIELD_TIMESTAMP, System.currentTimeMillis()));

            // 2. Delete STALE evidence (via service for transaction context)
            int staleRemoved = assessmentService.removeStaleAssessmentEvidence(caseId);
            if (staleRemoved > 0) {
                log.info("Removed {} stale assessment evidence records for case {}", staleRemoved, caseId);
                support.emit(sink, "assessment_stale_removed",
                        Map.of("removedCount", staleRemoved, FIELD_TIMESTAMP, System.currentTimeMillis()));
            }

            // 3. Load remaining evidence (PENDING + ANALYZED)
            var evidenceList = evidenceRepository.findByCaseId(caseId);
            if (evidenceList.isEmpty()) {
                assessmentService.markPendingAssessmentEvidenceAnalyzed(caseId);
                support.emit(sink, "assessment_reanalyze_complete", Map.of("analyzedDocuments", 0, "autoFilledCount", 0,
                        FIELD_TIMESTAMP, System.currentTimeMillis()));
                sink.complete();
                return;
            }

            // 4. Resolve page images from document groups (via page mappings, not
            // merged PDF)
            var allPages = new ArrayList<FileAttachmentDTO>();
            for (var ev : evidenceList) {
                var pages = loadGroupPageAttachments(ev.getDocumentId());
                allPages.addAll(pages);
            }

            if (allPages.isEmpty()) {
                log.warn("No page attachments found for assessment reanalysis of case {}", caseId);
                assessmentService.markPendingAssessmentEvidenceAnalyzed(caseId);
                support.emit(sink, "assessment_reanalyze_complete", Map.of("analyzedDocuments", evidenceList.size(),
                        "autoFilledCount", 0, FIELD_TIMESTAMP, System.currentTimeMillis()));
                sink.complete();
                return;
            }

            // 5. Run assessment analysis (overwrite=true: re-analyze all questions,
            // update existing answers)
            support.emit(sink, "assessment_analysis_started", Map.of(FIELD_CASE_ID, caseId, "documentCount",
                    evidenceList.size(), FIELD_TIMESTAMP, System.currentTimeMillis()));

            int autoFilledCount = assessmentService.executeAssessmentAnalysis(caseId, allPages, true);

            // 6. Mark PENDING as ANALYZED (always, regardless of analysis outcome)
            assessmentService.markPendingAssessmentEvidenceAnalyzed(caseId);

            // 7. Emit completion
            support.emit(sink, "assessment_analysis_completed", Map.of(FIELD_CASE_ID, caseId, "autoFilledCount",
                    autoFilledCount, FIELD_TIMESTAMP, System.currentTimeMillis()));

            support.emit(sink, "assessment_reanalyze_complete", Map.of("analyzedDocuments", evidenceList.size(),
                    "autoFilledCount", autoFilledCount, FIELD_TIMESTAMP, System.currentTimeMillis()));

            sink.complete();
            log.info("Assessment reanalyze stream completed for case: {}, auto-filled: {}", caseId, autoFilledCount);
        }
        catch (Exception e) {
            log.error("Error in assessment reanalyze stream for case: {}", caseId, e);
            sink.next(createSseEvent(EVENT_ERROR,
                    Map.of(FIELD_ERROR, "Assessment reanalyze processing failed: " + e.getMessage())));
            sink.complete();
        }
    }

    /**
     * Load page images from a DocumentGroup's page mappings. Uses DocumentPageService to
     * get visible pages (with own transaction), then requests temporal URLs for each page
     * image from the storage service.
     */
    private List<FileAttachmentDTO> loadGroupPageAttachments(String groupId) {
        try {
            List<DocumentPage> pages = documentPageService.getVisiblePagesInGroup(groupId);
            if (pages.isEmpty()) {
                log.warn("No visible pages in group {}", groupId);
                return List.of();
            }

            var pageStorageIds = pages.stream()
                .map(DocumentPage::getStorageId)
                .filter(id -> id != null && !id.isBlank())
                .toList();

            if (pageStorageIds.isEmpty()) {
                return List.of();
            }

            var detailsRequest = DocumentDetailsRequest.builder()
                .documentIds(pageStorageIds)
                .includeTemporalToken(true)
                .tokenExpirationSeconds(3600)
                .build();

            var response = storageClient.getDocumentDetails(detailsRequest);
            if (response.getBody() == null || response.getBody().isEmpty()) {
                return List.of();
            }

            var attachments = new ArrayList<FileAttachmentDTO>();
            int pageIndex = 0;
            for (var cloudFile : response.getBody()) {
                String temporalUrl = cloudFile.getTemporalUrl();
                if (temporalUrl != null && !temporalUrl.isBlank()) {
                    attachments.add(FileAttachmentDTO.builder()
                        .id(cloudFile.getId())
                        .name(String.format("page_%d.png", pageIndex))
                        .type(cloudFile.getFileType() != null ? cloudFile.getFileType() : "image/png")
                        .url(temporalUrl)
                        .size(cloudFile.getFileSize())
                        .pageIndex(pageIndex)
                        .build());
                }
                pageIndex++;
            }
            return attachments;
        }
        catch (Exception e) {
            log.warn("Failed to load page attachments for group {}: {}", groupId, e.getMessage());
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private String extractSectionKey(StreamConversationRequest request) {
        if (request.getMetadata() != null) {
            var value = request.getMetadata().get("sectionKey");
            if (value instanceof String s) {
                return s;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private String extractTarget(StreamConversationRequest request) {
        if (request.getMetadata() != null) {
            var value = request.getMetadata().get("target");
            if (value instanceof String s) {
                return s;
            }
        }
        return null;
    }

}
