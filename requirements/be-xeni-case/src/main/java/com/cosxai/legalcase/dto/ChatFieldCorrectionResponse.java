package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Response DTO for chat-based field corrections
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Response for natural language field correction processing")
public class ChatFieldCorrectionResponse {

    @Schema(description = "Whether the correction was successfully processed")
    private boolean success;

    @Schema(description = "Response message to user")
    private String message;

    @Schema(description = "List of field corrections that were applied")
    private List<FieldCorrection> appliedCorrections;

    @Schema(description = "List of field corrections that need user confirmation")
    private List<FieldCorrection> pendingCorrections;

    @Schema(description = "Validation results after applying corrections")
    private Map<String, Object> validationResults;

    @Schema(description = "Conversation actions available to user")
    private List<ConversationMessageDto.ConversationAction> actions;

    @Schema(description = "Processing timestamp")
    private LocalDateTime processedAt;

    @Schema(description = "Additional metadata about the processing")
    private Map<String, Object> metadata;

    /**
     * Field correction details
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldCorrection {

        @Schema(description = "Field path that was corrected", example = "personalDetails.placeOfBirth")
        private String fieldPath;

        @Schema(description = "Human-readable field name", example = "Place of Birth")
        private String fieldName;

        @Schema(description = "Previous value")
        private Object oldValue;

        @Schema(description = "New value applied")
        private Object newValue;

        @Schema(description = "Confidence score of the correction", example = "0.95")
        private Double confidence;

        @Schema(description = "How the field was extracted from natural language")
        private String extractionMethod;

        @Schema(description = "Status of the correction")
        private CorrectionStatus status;

        @Schema(description = "Reason for the correction")
        private String reason;

    }

    /**
     * Correction status
     */
    public enum CorrectionStatus {

        APPLIED, // Correction was automatically applied
        PENDING_CONFIRMATION, // Needs user confirmation
        FAILED, // Correction failed
        AMBIGUOUS // Multiple possible interpretations

    }

    /**
     * Create successful response with applied corrections
     */
    public static ChatFieldCorrectionResponse success(String message, List<FieldCorrection> corrections) {
        return ChatFieldCorrectionResponse.builder()
            .success(true)
            .message(message)
            .appliedCorrections(corrections)
            .processedAt(LocalDateTime.now())
            .build();
    }

    /**
     * Create response needing confirmation
     */
    public static ChatFieldCorrectionResponse needsConfirmation(String message, List<FieldCorrection> pending) {
        return ChatFieldCorrectionResponse.builder()
            .success(true)
            .message(message)
            .pendingCorrections(pending)
            .processedAt(LocalDateTime.now())
            .build();
    }

    /**
     * Create error response
     */
    public static ChatFieldCorrectionResponse error(String message) {
        return ChatFieldCorrectionResponse.builder()
            .success(false)
            .message(message)
            .processedAt(LocalDateTime.now())
            .build();
    }

}