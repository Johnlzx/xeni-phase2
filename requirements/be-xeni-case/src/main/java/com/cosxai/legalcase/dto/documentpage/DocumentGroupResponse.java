package com.cosxai.legalcase.dto.documentpage;

import com.cosxai.legalcase.domain.DocumentGroup.GroupStatus;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response DTO for document group information. Used in the Reference panel to display
 * grouped documents.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Document group information for UI display and management")
public class DocumentGroupResponse {

    @Schema(description = "Unique identifier for the document group", example = "cb1499a9-baac-4cd3-9d71-09acec1530aa")
    private String id;

    @Schema(description = "Document category code (e.g., 'FINANCIAL', 'IDENTITY')", example = "FINANCIAL")
    private String documentCategory;

    @Schema(description = "Fine-grained document type (e.g., 'BANK_STATEMENT', 'PASSPORT')", example = "BANK_STATEMENT")
    private String documentType;

    @Schema(description = "Human-readable display name for the group", example = "Personal Bank Statement")
    private String displayName;

    @Schema(description = "Current status of the group", example = "PENDING_REVIEW",
            allowableValues = { "DRAFT", "PENDING_REVIEW", "MERGED", "PROCESSING", "COMPLETED" })
    private GroupStatus status;

    @Schema(description = "Filename of the merged PDF document (available when status is MERGED or later)",
            example = "BankStatements_Consolidated.pdf")
    private String mergedDocumentFilename;

    @Schema(description = "Storage ID for downloading the merged document",
            example = "f1e2d3c4-b5a6-9807-6543-210fedcba987")
    private String mergedDocumentStorageId;

    @Schema(description = "File size of the merged document in bytes", example = "1245678")
    private Long mergedDocumentSize;

    @Schema(description = "Total number of pages across all documents in this group", example = "10", minimum = "0")
    private Integer totalPages;

    @Schema(description = "Number of source documents in this group", example = "3", minimum = "0")
    private Integer documentCount;

    @ArraySchema(schema = @Schema(implementation = PageThumbnailResponse.class))
    @Schema(description = "List of pages in this group for direct thumbnail display. Ordered by groupOrderIndex.")
    private List<PageThumbnailResponse> pages;

    @Schema(description = "Whether this group contains evidence-only documents (skips profile data extraction)",
            example = "true")
    private boolean isEvidenceOnly;

    @Schema(description = "AI classification confidence score (0.0 - 1.0). Higher values indicate more confident classification.",
            example = "0.95", minimum = "0.0", maximum = "1.0")
    private Double classificationConfidence;

    @Schema(description = "System-generated default name for the group", example = "Financial Documents")
    private String systemGeneratedName;

    @Schema(description = "Whether the user has set a custom display name (true if displayName differs from system default)",
            example = "true")
    private boolean hasCustomName;

    @Schema(description = "Count of newly added documents that haven't been reviewed yet", example = "2", minimum = "0")
    private Integer newDocumentCount;

    @Schema(description = "Count of newly added pages (PENDING_IN) that haven't been confirmed yet (for NEW badge display)",
            example = "5", minimum = "0")
    private Integer newPageCount;

    @Schema(description = "Count of pages that have been moved out to other groups (MOVED_OUT placeholders shown in pages list)",
            example = "2", minimum = "0")
    private Integer movedOutPageCount;

    @Schema(description = "Origin of the document group (e.g. UPLOAD, EMAIL)", example = "EMAIL")
    private String source;

    @Schema(description = "Timestamp when the group was created", example = "2025-01-15T10:30:00")
    private LocalDateTime createdAt;

    // === Compound Group Fields ===

    @Schema(description = "Whether this is a compound group that aggregates pages from multiple source groups",
            example = "false")
    private boolean isComposite;

    @Schema(description = "For compound groups: IDs of source groups whose pages are aggregated",
            example = "[\"group-id-1\", \"group-id-2\"]")
    private List<String> sourceGroupIds;

}
