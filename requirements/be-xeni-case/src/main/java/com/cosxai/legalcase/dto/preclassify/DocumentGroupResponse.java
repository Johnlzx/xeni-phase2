package com.cosxai.legalcase.dto.preclassify;

import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import com.cosxai.legalcase.domain.DocumentType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response DTO for a document group in pre-classification results.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Document group with classification details")
public class DocumentGroupResponse {

    /**
     * Group ID (for use in confirmation)
     */
    @Schema(description = "Document group ID", example = "grp-uuid-123")
    private String groupId;

    /**
     * Display name for the group
     */
    @Schema(description = "Group display name", example = "Bank Statements")
    private String groupName;

    /**
     * AI suggested document type
     */
    @Schema(description = "Suggested document type", example = "BANK_STATEMENT")
    private DocumentType suggestedType;

    /**
     * Classification confidence (0.0 - 1.0)
     */
    @Schema(description = "Classification confidence", example = "0.95")
    private Double confidence;

    /**
     * AI reasoning for classification
     */
    @Schema(description = "Classification reasoning")
    private String reasoning;

    /**
     * Current group status
     */
    @Schema(description = "Group status", example = "DRAFT")
    private GroupStatus status;

    /**
     * Whether AI recommends merging
     */
    @Schema(description = "Whether merge is recommended", example = "true")
    private boolean mergeRecommended;

    /**
     * AI reasoning for merge recommendation
     */
    @Schema(description = "Merge recommendation reasoning")
    private String mergeReasoning;

    /**
     * Whether this is evidence-only (suggested)
     */
    @Schema(description = "Whether documents are evidence-only", example = "false")
    private Boolean isEvidenceOnly;

    /**
     * Suggested merge order with reasoning
     */
    @Schema(description = "Suggested document order for merging")
    private List<DocumentOrderSuggestionResponse> suggestedOrder;

    /**
     * Documents in this group
     */
    @Schema(description = "Documents belonging to this group")
    private List<GroupedDocumentResponse> documents;

}
