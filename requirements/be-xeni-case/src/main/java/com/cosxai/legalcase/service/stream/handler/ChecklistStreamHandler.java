package com.cosxai.legalcase.service.stream.handler;

import com.cosxai.legalcase.domain.ChecklistSection;
import com.cosxai.legalcase.domain.SectionEvidence;
import com.cosxai.legalcase.dto.ConversationMessageType;
import com.cosxai.legalcase.dto.StreamConversationRequest;
import com.cosxai.legalcase.enums.DocumentAnalysisStatus;
import com.cosxai.legalcase.enums.SectionStatus;
import com.cosxai.legalcase.repository.CaseChecklistRepository;
import com.cosxai.legalcase.service.ChecklistService;
import com.cosxai.legalcase.service.GroupBatchProcessingService;
import com.cosxai.legalcase.service.stream.ConversationStreamHandler;
import com.cosxai.legalcase.service.stream.ConversationStreamSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.FluxSink;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static com.cosxai.legalcase.service.stream.ConversationConstants.*;
import static com.cosxai.legalcase.service.stream.SseEventUtils.createSseEvent;

/**
 * SSE stream handler for checklist generation pipeline. Orchestrates section generation,
 * document matching, OCR processing, profile consolidation, and completion calculation.
 */
@Component
@Order(30)
@RequiredArgsConstructor
@Slf4j
public class ChecklistStreamHandler implements ConversationStreamHandler {

    private final ChecklistService checklistService;

    private final CaseChecklistRepository checklistRepository;

    private final ConversationStreamSupport support;

    private final GroupBatchProcessingService groupBatchProcessingService;

    @Override
    public boolean supports(String messageType) {
        return ConversationMessageType.CHECKLIST.getValue().equalsIgnoreCase(messageType);
    }

    @Override
    public void handle(FluxSink<String> sink, String caseId, StreamConversationRequest request) {
        log.info("Starting checklist stream for case: {}", caseId);
        support.runAsync(() -> processChecklistStream(sink, caseId));
    }

    private void processChecklistStream(FluxSink<String> sink, String caseId) {
        try {
            // 1. Stream connected
            support.emit(sink, EVENT_STREAM_CONNECTED,
                    Map.of(FIELD_CASE_ID, caseId, "type", "checklist", FIELD_TIMESTAMP, System.currentTimeMillis()));

            // 2. Generate sections
            checklistService.generateSections(caseId);
            var checklist = checklistRepository.findByCaseId(caseId).orElse(null);
            if (checklist == null) {
                support.emitError(sink, EVENT_ERROR, "Failed to create checklist for case " + caseId);
                sink.complete();
                return;
            }

            var sectionKeys = checklist.getSections().stream().map(ChecklistSection::getSectionKey).toList();
            support.emit(sink, "checklist_sections_generated", Map.of("sectionCount", sectionKeys.size(), "sectionKeys",
                    sectionKeys, FIELD_TIMESTAMP, System.currentTimeMillis()));

            // 3. Match document groups to sections (all PENDING)
            checklistService.matchDocumentsToSections(caseId);
            checklist = checklistRepository.findByCaseId(caseId).orElse(checklist);

            for (var section : checklist.getSections()) {
                for (var ev : section.getEvidence()) {
                    support.emit(sink, "checklist_document_matched",
                            Map.of("sectionKey", section.getSectionKey(), "documentId", ev.getDocumentId(),
                                    "documentType", ev.getDocumentType(), FIELD_TIMESTAMP, System.currentTimeMillis()));
                }
            }

            // 4. Process matched groups per section in parallel (section-targeted schema)
            // Set ANALYZING status on sections that have processable evidence before OCR
            // starts
            for (var section : checklist.getSections()) {
                var hasProcessable = section.getEvidence()
                    .stream()
                    .anyMatch(ev -> ev.getAnalysisStatus() == DocumentAnalysisStatus.PENDING
                            || ev.getAnalysisStatus() == DocumentAnalysisStatus.ANALYZED);
                if (hasProcessable) {
                    checklistService.setSectionAnalyzingStatus(caseId, section.getSectionKey());
                    support.emit(sink, "checklist_section_updated", Map.of("sectionKey", section.getSectionKey(),
                            FIELD_STATUS, SectionStatus.ANALYZING.name(), FIELD_TIMESTAMP, System.currentTimeMillis()));
                }
            }

            var sectionExecutor = support.getExecutor();
            var sectionFutures = checklist.getSections().stream().map(section -> CompletableFuture.runAsync(() -> {
                var sectionGroupIds = section.getEvidence()
                    .stream()
                    .filter(ev -> ev.getAnalysisStatus() == DocumentAnalysisStatus.PENDING)
                    .map(SectionEvidence::getDocumentId)
                    .distinct()
                    .toList();

                if (sectionGroupIds.isEmpty()) {
                    return;
                }

                support.emit(sink, "checklist_section_processing_started",
                        Map.of("sectionKey", section.getSectionKey(), "groupCount", sectionGroupIds.size(),
                                FIELD_STATUS, SectionStatus.ANALYZING.name(), FIELD_TIMESTAMP,
                                System.currentTimeMillis()));

                groupBatchProcessingService.processAndConsolidate(caseId, sectionGroupIds, sink,
                        "checklist-" + section.getSectionKey(), section.getMolecules());

                log.info("Section {} processing completed: {} groups", section.getSectionKey(), sectionGroupIds.size());
            }, sectionExecutor)).toList();

            CompletableFuture.allOf(sectionFutures.toArray(CompletableFuture[]::new)).join();

            // 5. Mark refs as ANALYZED + calculate section completion
            checklist = checklistRepository.findByCaseId(caseId).orElse(checklist);
            for (var section : checklist.getSections()) {
                checklistService.markSectionRefsAnalyzed(caseId, section.getSectionKey());
                checklistService.updateSectionCompletion(caseId, section.getSectionKey());

                // Re-fetch section for updated stats
                var updatedChecklist = checklistRepository.findByCaseId(caseId).orElse(checklist);
                var updatedSection = updatedChecklist.getSections()
                    .stream()
                    .filter(s -> s.getSectionKey().equals(section.getSectionKey()))
                    .findFirst()
                    .orElse(section);

                // Emit analyzed events for all refs
                for (var ev : updatedSection.getEvidence()) {
                    if (ev.getAnalysisStatus() == DocumentAnalysisStatus.ANALYZED) {
                        support.emit(sink, "checklist_document_analyzed",
                                Map.of("sectionKey", section.getSectionKey(), "documentId", ev.getDocumentId(),
                                        "documentName", ev.getDocumentName() != null ? ev.getDocumentName() : "",
                                        FIELD_TIMESTAMP, System.currentTimeMillis()));
                    }
                }

                var sectionStatus = updatedSection.getCompletedFields() == 0 ? SectionStatus.NOT_STARTED
                        : updatedSection.getCompletedFields() >= updatedSection.getTotalFields()
                                ? SectionStatus.COMPLETE : SectionStatus.IN_PROGRESS;
                support.emit(sink, "checklist_section_updated",
                        Map.of("sectionKey", section.getSectionKey(), "completionPercentage",
                                updatedSection.getCompletionPercentage(), "completedFields",
                                updatedSection.getCompletedFields(), "totalFields", updatedSection.getTotalFields(),
                                FIELD_STATUS, sectionStatus.name(), FIELD_TIMESTAMP, System.currentTimeMillis()));
            }

            // 6. Update overall completion
            checklistService.updateOverallCompletion(caseId);
            checklist = checklistRepository.findByCaseId(caseId).orElse(checklist);

            support.emit(sink, "checklist_overall_updated",
                    Map.of("overallCompletion", checklist.getOverallCompletion(), FIELD_STATUS,
                            checklist.getStatus().name(), FIELD_TIMESTAMP, System.currentTimeMillis()));

            // 7. Complete
            support.emit(sink, "checklist_complete",
                    Map.of("overallCompletion", checklist.getOverallCompletion(), FIELD_STATUS,
                            checklist.getStatus().name(), FIELD_MESSAGE, "Checklist generation complete",
                            FIELD_TIMESTAMP, System.currentTimeMillis()));

            sink.complete();
            log.info("Checklist stream completed for case: {}", caseId);
        }
        catch (Exception e) {
            log.error("Error in checklist stream for case: {}", caseId, e);
            sink.next(
                    createSseEvent(EVENT_ERROR, Map.of(FIELD_ERROR, "Checklist processing failed: " + e.getMessage())));
            sink.complete();
        }
    }

}
