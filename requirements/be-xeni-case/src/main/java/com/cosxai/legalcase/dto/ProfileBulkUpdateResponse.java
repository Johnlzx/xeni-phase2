package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Response DTO for bulk profile field update operation
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Response for bulk profile field update operation")
public class ProfileBulkUpdateResponse {

    @Schema(description = "Case ID", example = "case-123")
    private String caseId;

    @Schema(description = "Total number of fields to update", example = "5")
    private int totalFields;

    @Schema(description = "Number of successfully updated fields", example = "4")
    private int successfulUpdates;

    @Schema(description = "Number of failed field updates", example = "1")
    private int failedUpdates;

    @Schema(description = "List of successful field updates")
    private List<FieldUpdateResult> successfulResults;

    @Schema(description = "List of failed field updates")
    private List<FieldUpdateResult> failedResults;

    @Schema(description = "New completion percentage after updates", example = "80")
    private Integer completionPercentage;

    @Schema(description = "Number of fields populated after updates", example = "18")
    private Integer fieldsPopulated;

    /**
     * Check if there were any failures
     */
    public boolean hasFailures() {
        return failedUpdates > 0;
    }

    /**
     * Get count of successful updates
     */
    public int getSuccessfulUpdates() {
        return successfulResults != null ? successfulResults.size() : 0;
    }

    /**
     * Builder class for ProfileBulkUpdateResponse
     */
    public static class Builder {

        private String caseId;

        private int totalFields;

        private List<FieldUpdateResult> successfulResults = new ArrayList<>();

        private List<FieldUpdateResult> failedResults = new ArrayList<>();

        private Integer completionPercentage;

        private Integer fieldsPopulated;

        public Builder caseId(String caseId) {
            this.caseId = caseId;
            return this;
        }

        public Builder totalFields(int totalFields) {
            this.totalFields = totalFields;
            return this;
        }

        public Builder completionPercentage(Integer completionPercentage) {
            this.completionPercentage = completionPercentage;
            return this;
        }

        public Builder fieldsPopulated(Integer fieldsPopulated) {
            this.fieldsPopulated = fieldsPopulated;
            return this;
        }

        public Builder addSuccessfulUpdate(String fieldPath, Object value) {
            successfulResults.add(FieldUpdateResult.builder().fieldPath(fieldPath).success(true).value(value).build());
            return this;
        }

        public Builder addFailedUpdate(String fieldPath, String errorMessage) {
            failedResults.add(
                    FieldUpdateResult.builder().fieldPath(fieldPath).success(false).errorMessage(errorMessage).build());
            return this;
        }

        public ProfileBulkUpdateResponse build() {
            return new ProfileBulkUpdateResponse(caseId, totalFields, successfulResults.size(), failedResults.size(),
                    successfulResults, failedResults, completionPercentage, fieldsPopulated);
        }

    }

    /**
     * Create a new builder instance
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Individual field update result
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @lombok.Builder
    @Schema(description = "Result of a single field update")
    public static class FieldUpdateResult {

        @Schema(description = "Field path", example = "personalDetails.firstName")
        private String fieldPath;

        @Schema(description = "Whether the update was successful", example = "true")
        private boolean success;

        @Schema(description = "The updated value (if successful)", example = "John")
        private Object value;

        @Schema(description = "Error message (if failed)", example = "Invalid field path")
        private String errorMessage;

    }

}