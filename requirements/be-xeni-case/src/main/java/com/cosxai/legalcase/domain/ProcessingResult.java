package com.cosxai.legalcase.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProcessingResult {

    private boolean success;

    private DocumentContext context;

    private List<ProcessingError> errors;

    // Enhanced fields for UI display
    private String documentId;

    private String documentTitle;

    private DocumentType documentType;

    private CaseDocument.DocumentStatus documentStatus;

    private CaseDocument.DocumentCategory documentCategory;

    private String storageId;

    private Long fileSize;

    private String fileType;

    private LocalDateTime processedAt;

    private Long processingTimeMs;

    private String classificationConfidence;

    private Map<String, Object> extractedData;

    public static ProcessingResult success(DocumentContext context) {
        ProcessingResult result = new ProcessingResult();
        result.setSuccess(true);
        result.setContext(context);
        result.setErrors(context.getErrors());
        populateResultFromContext(result, context);
        return result;
    }

    public static ProcessingResult failure(DocumentContext context) {
        ProcessingResult result = new ProcessingResult();
        result.setSuccess(false);
        result.setContext(context);
        result.setErrors(context.getErrors());
        populateResultFromContext(result, context);
        return result;
    }

    /**
     * Populate result fields from context for UI display
     */
    private static void populateResultFromContext(ProcessingResult result, DocumentContext context) {
        result.setDocumentId(context.getDocumentId());
        result.setDocumentType(context.getDocumentType());
        result.setStorageId(context.getStorageId());
        result.setFileSize(context.getFileSize());
        result.setFileType(context.getFileType());
        result.setClassificationConfidence(context.getClassificationConfidence());
        result.setExtractedData(context.getExtractedData());
        result.setProcessedAt(LocalDateTime.now());

        // Generate document title
        if (context.getUploadedFile() != null && context.getDocumentType() != null) {
            result.setDocumentTitle(String.format("%s - %s", context.getDocumentType().name(),
                    context.getUploadedFile().getOriginalFilename()));
        }

        // Determine document status
        if (context.hasErrors()) {
            result.setDocumentStatus(CaseDocument.DocumentStatus.REJECTED);
        }
        else {
            Map<String, Object> analysisResult = (Map<String, Object>) context.getMetadata().get("analysis_result");
            if (analysisResult != null && "Issues Found".equals(analysisResult.get("status"))) {
                result.setDocumentStatus(CaseDocument.DocumentStatus.REJECTED);
            }
            else {
                result.setDocumentStatus(CaseDocument.DocumentStatus.COMPLETED);
            }
        }

        // Determine document category
        result.setDocumentCategory(CaseDocument.DocumentCategory.fromDocumentType(context.getDocumentType()));
    }

}
