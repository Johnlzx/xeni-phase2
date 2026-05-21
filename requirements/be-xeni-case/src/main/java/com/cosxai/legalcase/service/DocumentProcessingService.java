package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentContext;
import com.cosxai.legalcase.dto.DocumentProcessingResponse;
import com.cosxai.legalcase.dto.ProcessingTaskStatus;

import java.util.List;

/**
 * Service interface for asynchronous document processing
 */
public interface DocumentProcessingService {

    /**
     * All-in-one document processing method for streaming scenarios Combines validation,
     * file download, context setup, and processing pipeline
     * @param caseId Case ID
     * @param profileId Profile ID
     * @param documentId Document ID
     * @param description Optional document description
     * @param batchContext Batch processing context
     * @param progressCallback Progress callback for streaming
     * @return Processing response
     */
    DocumentProcessingResponse processDocumentWithStreaming(String caseId, String profileId, String documentId,
            String description, DocumentContext batchContext, ProgressCallback progressCallback);

    /**
     * Get all active processing tasks for a case
     * @param caseId Case ID
     * @return List of active tasks
     */
    List<ProcessingTaskStatus> getActiveTasksForCase(String caseId);

}