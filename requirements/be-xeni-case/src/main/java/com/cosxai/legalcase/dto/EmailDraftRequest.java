package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO for email draft thread creation request
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Request object for creating email draft threads with specific field filters")
public class EmailDraftRequest {

    /**
     * Type of email to draft Examples: 'follow-up', 'document-request', 'notification',
     * 'general'
     */
    @Size(max = 50, message = "Email type must be between 1 and 50 characters, default 'general'")
    @Schema(description = "Type of email to draft", example = "document-request",
            allowableValues = { "follow-up", "document-request", "notification", "general", "update", "reminder" },
            defaultValue = "general")
    private String emailType = "general";

    /**
     * Additional context for the email draft
     */
    @Size(max = 1000, message = "Context must not exceed 1000 characters")
    @Schema(description = "Additional context information for the email draft generation",
            example = "Please focus on urgent missing documents for visa application", maxLength = 1000)
    private String context;

    /**
     * Selected missing field paths to include in the email draft If null or empty, all
     * missing fields will be included Example: ["Personal details", "Employment start
     * date"]
     */
    @ArraySchema(schema = @Schema(description = "Field path identifier", example = "personalDetails.dateOfBirth"))
    @Schema(description = "Selected missing field paths to include in the email draft. "
            + "If null or empty, all missing fields will be included. "
            + "Use field paths from the missing fields API to filter specific fields.",
            example = "[\"personalDetails.dateOfBirth\", \"employmentDetails.startDate\"]")
    private List<String> fields;

}