package com.cosxai.legalcase.dto.preclassify;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for a document's suggested position in merge order.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Document order suggestion for merging")
public class DocumentOrderSuggestionResponse {

    /**
     * Document ID
     */
    @Schema(description = "Document ID", example = "doc-uuid-123")
    private String documentId;

    /**
     * Suggested position in merge order (1-based)
     */
    @Schema(description = "Position in merge order (1-based)", example = "1")
    private Integer position;

    /**
     * Reasoning for this position
     */
    @Schema(description = "Reasoning for position", example = "January 2025 statement")
    private String reasoning;

    /**
     * Extracted date from document content
     */
    @Schema(description = "Extracted date", example = "2025-01")
    private String extractedDate;

}
