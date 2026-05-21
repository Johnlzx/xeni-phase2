package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response DTO for email template with missing fields
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Email template with missing fields information")
public class EmailTemplateResponse {

    @Schema(description = "Email subject",
            example = "Action Required: Incomplete Information for Your Skilled Worker Visa Application")
    private String subject;

    @Schema(description = "Email body content in HTML format")
    private String htmlBody;

    @Schema(description = "Email body content in plain text format")
    private String textBody;

    @Schema(description = "Case ID", example = "case-123")
    private String caseId;

    @Schema(description = "Client name", example = "John Doe")
    private String clientName;

    @Schema(description = "Visa type", example = "SKILLED_WORKER")
    private String visaType;

    @Schema(description = "List of missing fields with details")
    private List<MissingFieldInfo> missingFields;

    @Schema(description = "Number of missing fields", example = "4")
    private int missingFieldsCount;

    @Schema(description = "Completion percentage", example = "75")
    private Integer completionPercentage;

    /**
     * Missing field information for email template
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Information about a missing field")
    public static class MissingFieldInfo {

        @Schema(description = "Field path", example = "employmentDetails.startDate")
        private String fieldPath;

        @Schema(description = "Display name for the field", example = "Employment Start Date")
        private String title;

        @Schema(description = "Field category", example = "Employment Details")
        private String category;

        @Schema(description = "Whether this field is required", example = "true")
        private boolean required;

        @Schema(description = "Field type", example = "date")
        private String fieldType;

        @Schema(description = "Description or help text for the field")
        private String description;

        /**
         * Detailed field definition for complex fields (arrays, objects)
         */
        @Schema(description = "Field definition for complex fields like arrays and objects")
        private FieldSchema fieldDefinition;

    }

}