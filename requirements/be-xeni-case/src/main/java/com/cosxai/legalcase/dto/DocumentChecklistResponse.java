package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.domain.DocumentType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response DTO for document checklist information
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentChecklistResponse {

    private int totalRequiredDocuments;

    private int uploadedDocuments;

    private int documentsWithIssues;

    private List<DocumentChecklistItem> documentItems;

    /**
     * Individual document checklist item
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DocumentChecklistItem {

        private DocumentType documentType;

        private String documentDisplayName;

        private boolean isRequired;

        private boolean isUploaded;

        private boolean hasIssues;

        private boolean isMarkedAsValid;

        private String documentId;

        private String uploadStatus;

        private LocalDateTime uploadedAt;

        private List<DocumentIssue> issues;

        private String actionNeeded;

    }

    /**
     * Document issue information
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DocumentIssue {

        private String issueType;

        private String severity;

        private String description;

        private String suggestion;

    }

}