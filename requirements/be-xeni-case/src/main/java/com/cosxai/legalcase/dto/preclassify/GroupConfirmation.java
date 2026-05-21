package com.cosxai.legalcase.dto.preclassify;

import com.cosxai.legalcase.domain.DocumentType.DocumentCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Simplified user confirmation for a document group.
 *
 * Only groupId is required. All other fields are optional and will use sensible defaults:
 * - confirmedCategory: defaults to group's suggestedCategory - mergeOrder: defaults to
 * existing groupOrderIndex order - isEvidence: defaults to false
 *
 * Note: Page merging is now handled separately via the
 * /cases/{caseId}/document-groups/{groupId}/merge endpoint.
 *
 * This allows the simplest confirmation to be just: { "groupId": "grp-123" }
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Confirmation for a document group. Only groupId is required.")
public class GroupConfirmation {

    /**
     * ID of the DocumentGroup being confirmed (required)
     */
    @Schema(description = "Document group ID", example = "grp-uuid-123", requiredMode = Schema.RequiredMode.REQUIRED)
    private String groupId;

    /**
     * Override document category. If null, uses the group's suggestedCategory. Categories
     * are coarse-grained (IDENTITY, FINANCIAL, etc.) for organizing groups.
     */
    @Schema(description = "Override document category (default: use suggested category)", example = "FINANCIAL")
    private DocumentCategory confirmedCategory;

    /**
     * User-specified merge order (page IDs in order). If null, uses existing
     * groupOrderIndex order.
     */
    @Schema(description = "Page IDs in merge order (default: use existing order)")
    private List<String> mergeOrder;

    /**
     * Whether this group contains evidence-only documents. If null, defaults to false.
     */
    @Schema(description = "Whether documents are evidence-only (default: false)", example = "false")
    private Boolean isEvidence = false;

    // Convenience methods with defaults

    /**
     * Returns isEvidence value, defaulting to false if not specified.
     */
    public boolean isEvidence() {
        return isEvidence != null && isEvidence;
    }

}
