package com.cosxai.legalcase.service.workflow.impl;

import com.cosxai.legalcase.client.storage.StorageClient;
import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.domain.DocumentGroup;
import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.enums.WorkflowType;
import com.cosxai.legalcase.repository.CaseDocumentRepository;
import com.cosxai.legalcase.schema.SchemaMatchResult;
import com.cosxai.legalcase.service.DocumentGroupService;
import com.cosxai.legalcase.service.DocumentPageService;
import com.cosxai.legalcase.service.PageExtractionService;
import com.cosxai.legalcase.service.ProcessingStatusStreamer;
import com.cosxai.legalcase.service.workflow.node.DirectProfileConsolidationNode;
import com.cosxai.legalcase.service.workflow.node.PostConsolidationCleanupNode;
import com.cosxai.legalcase.service.workflow.node.TypedOcrProcessingNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Workflow for case note document processing using storage-based page extraction.
 *
 * <p>
 * Extends {@link AbstractDirectWorkflow} with case note-specific configuration. Case
 * notes establish baseline case information alongside passport data.
 */
@Slf4j
@Service("caseNoteDirectWorkflow")
public class CaseNoteDirectWorkflow extends AbstractDirectWorkflow {

    public CaseNoteDirectWorkflow(TypedOcrProcessingNode typedOcrProcessingNode,
            DirectProfileConsolidationNode directProfileConsolidationNode,
            PostConsolidationCleanupNode postConsolidationCleanupNode, DocumentGroupService documentGroupService,
            DocumentPageService documentPageService, PageExtractionService pageExtractionService,
            CaseDocumentRepository caseDocumentRepository, StorageClient storageClient,
            ProcessingStatusStreamer processingStatusStreamer) {
        super(typedOcrProcessingNode, directProfileConsolidationNode, postConsolidationCleanupNode,
                documentGroupService, documentPageService, pageExtractionService, caseDocumentRepository, storageClient,
                processingStatusStreamer);
    }

    @Override
    protected DocumentType getDocumentType() {
        return DocumentType.CASE_NOTE;
    }

    @Override
    protected DocumentType.DocumentCategory getDocumentCategory() {
        return DocumentType.DocumentCategory.CASE_NOTES;
    }

    @Override
    protected WorkflowType getWorkflowType() {
        return WorkflowType.CASE_NOTE_DIRECT;
    }

    @Override
    protected List<SchemaMatchResult> getDefaultSchemas() {
        // Case notes can contain various information - use broad schema matching
        // return List.of(
        // new SchemaMatchResult("molecules/Base", 0.8, "Case note general fields"),
        // new SchemaMatchResult("molecules/PersonalDetails", 0.7, "Personal details from
        // case notes"));
        return Collections.emptyList();
    }

    @Override
    protected String getWorkflowName() {
        return "case-note";
    }

    /**
     * Case notes are always applicant-only, regardless of AI detection.
     */
    @Override
    protected String getDefaultRole() {
        return "applicant";
    }

    /**
     * Override to reuse existing CASE_NOTES group if one was already created (e.g., by
     * PassportDirectWorkflow which creates CASE_NOTE group alongside passport). This
     * prevents duplicate groups like "case_notes" and "case_notes_1".
     */
    @Override
    protected DocumentGroup createDocumentGroup(DocumentContext context) {
        String caseId = context.getCaseId();
        String documentId = context.getDocumentId();

        if (documentId == null) {
            log.warn("No document ID in context, skipping DocumentGroup creation");
            return null;
        }

        // First, check if a CASE_NOTES group already exists for this case
        List<DocumentGroup> existingGroups = documentGroupService.findByCaseId(caseId);
        DocumentGroup existingCaseNoteGroup = existingGroups.stream()
            .filter(g -> g.getSuggestedCategory() == DocumentType.DocumentCategory.CASE_NOTES
                    || g.getConfirmedCategory() == DocumentType.DocumentCategory.CASE_NOTES)
            .findFirst()
            .orElse(null);

        if (existingCaseNoteGroup != null) {
            // Ensure role is set to applicant (may be null if created by passport
            // workflow)
            if (existingCaseNoteGroup.getRole() == null) {
                documentGroupService.updateGroupRole(existingCaseNoteGroup.getId(), "applicant");
                existingCaseNoteGroup.setRole("applicant");
            }
            log.info("Reusing existing CASE_NOTES group {} for case {} (created by passport workflow)",
                    existingCaseNoteGroup.getId(), caseId);
            return existingCaseNoteGroup;
        }

        // No existing group found, create a new one using parent implementation
        return super.createDocumentGroup(context);
    }

    /**
     * Override to check for existing pages when reusing a CASE_NOTES group.
     *
     * <p>
     * When reusing an existing group, pages from the same document may already exist
     * (e.g., if the workflow was run twice for the same document). This prevents page
     * duplication by returning existing pages instead of creating new ones.
     */
    @Override
    protected List<DocumentPage> createDocumentPagesInGroup(DocumentContext context, DocumentGroup targetGroup,
            String documentId) {
        if (targetGroup == null || documentId == null) {
            log.warn("Missing group or document ID, skipping page creation");
            return List.of();
        }

        // Check if pages for this document already exist in the target group
        List<DocumentPage> existingPagesInGroup = documentPageService.getPagesInGroup(targetGroup.getId());
        Set<String> existingDocumentIds = existingPagesInGroup.stream()
            .map(p -> p.getSourceDocument() != null ? p.getSourceDocument().getId() : null)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

        if (existingDocumentIds.contains(documentId)) {
            // Pages for this document already exist in the group - return them instead of
            // creating duplicates
            List<DocumentPage> documentPages = existingPagesInGroup.stream()
                .filter(p -> p.getSourceDocument() != null && documentId.equals(p.getSourceDocument().getId()))
                .toList();
            log.info("Found {} existing pages for document {} in group {} - skipping page creation to avoid duplicates",
                    documentPages.size(), documentId, targetGroup.getId());
            return documentPages;
        }

        // No existing pages for this document - create new ones using parent
        // implementation
        return super.createDocumentPagesInGroup(context, targetGroup, documentId);
    }

}
