package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.dto.DocumentProcessingResponse;

/**
 * Service interface for group-based document processing.
 *
 * Unlike document-based processing, group processing: - Uses pre-classified page images
 * from DocumentPage entities - Skips PreprocessingNode (page images already extracted) -
 * Pre-sets document type to trigger ClassificationNode's schema-match-only mode -
 * Processes pages in user-confirmed groupOrderIndex order
 */
public interface GroupProcessingService {

    /**
     * Process a DocumentGroup with streaming progress callbacks.
     *
     * This method: 1. Loads page images from storage using page.storageId 2. Sets
     * document type from group.suggestedDocumentType (triggers schema-match-only mode) 3.
     * Runs ClassificationNode for schema matching only (not document classification) 4.
     * Runs TypedOcrProcessingNode with matched schemas 5. Runs ValidationNode and
     * ProfileConsolidationNode
     * @param caseId Case ID
     * @param groupId DocumentGroup ID to process
     * @param batchContext Shared batch processing context
     * @param progressCallback Progress callback for streaming updates
     * @return Processing response
     */
    DocumentProcessingResponse processGroupWithStreaming(String caseId, String groupId, DocumentContext batchContext,
            ProgressCallback progressCallback);

}
