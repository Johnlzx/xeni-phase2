package com.cosxai.legalcase.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Type;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Represents a group of related documents that share the same classification.
 *
 * DocumentGroups are created during pre-classification to organize uploaded files by
 * type. Users can confirm classifications, adjust merge order, and optionally merge
 * documents within a group into a single PDF.
 *
 * Example workflow: 1. User uploads 12 bank statement PDFs 2. Pre-classification creates
 * a DocumentGroup with suggestedType = BANK_STATEMENT 3. User confirms the classification
 * and chooses to merge 4. System merges PDFs in user-specified order 5. Merged document
 * is processed through the workflow
 */
@Entity
@Table(name = "document_groups", schema = "legalcase")
@Getter
@Setter
@ToString(exclude = { "legalCase", "pages" })
@EqualsAndHashCode(callSuper = true, exclude = { "legalCase", "pages" })
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentGroup extends BaseMultiTenantEntity {

    /**
     * Standard name for the UNCLASSIFIED group used during pre-classification. This group
     * serves as a temporary holding area for pages while classification runs.
     */
    public static final String UNCLASSIFIED_GROUP_NAME = "Unclassified";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "case_id", nullable = false)
    @JsonIgnore
    private LegalCase legalCase;

    /**
     * Display name for the group (e.g., "Bank Statements", "Utility Bills")
     */
    @Column(name = "group_name", nullable = false)
    private String groupName;

    /**
     * AI suggested category for this group (derived from document classification)
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "suggested_category")
    private DocumentType.DocumentCategory suggestedCategory;

    /**
     * User confirmed category (set after user confirmation or template selection)
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "confirmed_category")
    private DocumentType.DocumentCategory confirmedCategory;

    /**
     * Fine-grained document type for this group (e.g., BANK_STATEMENT, PASSPORT).
     * Provides more specific classification than the coarse-grained category.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "document_type")
    private DocumentType documentType;

    /**
     * Group status in the classification/merge workflow
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private GroupStatus status = GroupStatus.DRAFT;

    /**
     * Previous status before page moves started. Used to restore status when all pending
     * page moves are reverted (round-trip scenario). Only set when transitioning from
     * MERGED/COMPLETED to PENDING_REVIEW due to page moves.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status")
    private GroupStatus previousStatus;

    /**
     * Whether the group has been reordered since last merge. Set to true when intra-group
     * reorder happens on MERGED/COMPLETED group. Reset to false after re-merge.
     */
    @Column(name = "has_order_change")
    @Builder.Default
    private Boolean hasOrderChange = Boolean.FALSE;

    /**
     * Snapshot of page order before any reordering. Stored as JSON array of page IDs:
     * ["page1-id", "page2-id", ...]
     *
     * Used for round-trip detection: - Set when first reorder happens on MERGED/COMPLETED
     * group - Cleared when current order matches original (round-trip complete) - Cleared
     * after re-merge
     */
    @Type(JsonType.class)
    @Column(name = "original_page_order", columnDefinition = "jsonb")
    private List<String> originalPageOrder;

    /**
     * AI classification confidence (0.0 - 1.0)
     */
    @Column(name = "classification_confidence")
    private Double classificationConfidence;

    /**
     * AI reasoning for the classification
     */
    @Column(name = "classification_reasoning", length = 1000)
    private String classificationReasoning;

    /**
     * Whether AI recommends merging documents in this group
     */
    @Column(name = "merge_recommended")
    @Builder.Default
    private Boolean mergeRecommended = Boolean.FALSE;

    /**
     * AI reasoning for merge recommendation
     */
    @Column(name = "merge_reasoning", length = 500)
    private String mergeReasoning;

    /**
     * LLM suggested order for merging (with reasoning per document).
     * @deprecated Use PageGroupMapping.orderIndex for actual page order. This field is
     * retained for legacy compatibility only.
     */
    @Deprecated(forRemoval = true)
    @Type(JsonType.class)
    @Column(name = "suggested_order", columnDefinition = "jsonb")
    private List<OrderSuggestion> suggestedOrder;

    /**
     * User confirmed order for merging (document IDs in order).
     * @deprecated Order is now managed via PageGroupMapping.orderIndex. This field is
     * retained for legacy compatibility only.
     */
    @Deprecated(forRemoval = true)
    @Type(JsonType.class)
    @Column(name = "confirmed_order", columnDefinition = "jsonb")
    private List<String> confirmedOrder;

    /**
     * Reference to merged document (after merge is complete)
     */
    @Column(name = "merged_document_id")
    private String mergedDocumentId;

    /**
     * Storage ID of the merged PDF for UK gov submission
     */
    @Column(name = "merged_document_storage_id")
    private String mergedDocumentStorageId;

    /**
     * Filename of the merged document (e.g., BankStatements_Consolidated.pdf)
     */
    @Column(name = "merged_document_filename")
    private String mergedDocumentFilename;

    /**
     * Size of the merged document in bytes
     */
    @Column(name = "merged_document_size")
    private Long mergedDocumentSize;

    /**
     * Total number of pages across all documents in this group
     */
    @Column(name = "total_pages")
    private Integer totalPages;

    /**
     * Whether this is the Unclassified group for unknown/multi-type documents
     */
    @Column(name = "is_unclassified")
    @Builder.Default
    private Boolean isUnclassified = Boolean.FALSE;

    /**
     * Whether this group contains evidence-only documents that skip profile consolidation
     */
    @Column(name = "is_evidence_only")
    @Builder.Default
    private Boolean isEvidenceOnly = Boolean.FALSE;

    /**
     * Origin of this document group. Tracks how the documents entered the system. Values:
     * UPLOAD (UI upload), EMAIL (inbound email via be-core-messaging), API (external
     * integration), etc.
     */
    @Column(name = "source", length = 50)
    private String source;

    /**
     * OCR extracted data stored as JSON string. Used for group-based processing where
     * data is extracted from merged pages. This is analogous to CaseDocument.metadataJson
     * but for groups.
     */
    @Column(name = "metadata_json", columnDefinition = "TEXT")
    private String metadataJson;

    /**
     * Auto-generated name from classification, preserved as the default display name. Set
     * once during group creation and never modified by the system after that.
     */
    @Column(name = "system_generated_name")
    private String systemGeneratedName;

    /**
     * User-overridden display name. When set, this takes priority over
     * systemGeneratedName. Set to null to revert to the system-generated default.
     */
    @Column(name = "user_custom_name")
    private String userCustomName;

    /**
     * Group-level metadata stored as JSON. Contains aggregated role from pages.
     *
     * Schema: { "role": "applicant" }
     */
    @Type(JsonType.class)
    @Column(name = "group_metadata", columnDefinition = "jsonb")
    private Map<String, Object> groupMetadata;

    /**
     * Pages belonging to this group (for page-level management).
     * @deprecated Use pageMappings instead. This field uses the legacy FK relationship
     * (DocumentPage.assignedGroup) which will be removed in a future version.
     */
    @Deprecated(forRemoval = true)
    @OneToMany(mappedBy = "assignedGroup", fetch = FetchType.LAZY)
    @OrderBy("groupOrderIndex ASC")
    @Builder.Default
    private List<DocumentPage> pages = new ArrayList<>();

    /**
     * Page mappings for this group (new 1:N model). Prefer this over the deprecated
     * `pages` field. Supports compound documents where pages can belong to multiple
     * groups.
     */
    @OneToMany(mappedBy = "group", fetch = FetchType.LAZY)
    @OrderBy("orderIndex ASC")
    @Builder.Default
    private List<PageGroupMapping> pageMappings = new ArrayList<>();

    // === Enums ===

    /**
     * Get the effective category (confirmed if available, otherwise suggested)
     */
    public DocumentType.DocumentCategory getEffectiveCategory() {
        return confirmedCategory != null ? confirmedCategory : suggestedCategory;
    }

    /**
     * Get the display name for the group. Priority: userCustomName > systemGeneratedName
     * > groupName (legacy fallback)
     */
    public String getDisplayName() {
        if (userCustomName != null && !userCustomName.isBlank()) {
            return userCustomName;
        }
        return systemGeneratedName != null ? systemGeneratedName : groupName;
    }

    /**
     * Check if the user has set a custom display name.
     */
    public boolean hasCustomName() {
        return userCustomName != null && !userCustomName.isBlank();
    }

    // === Group Metadata Helper Methods ===

    /**
     * Get the role of the document owner (applicant, sponsor, dependant, adviser).
     * Aggregated from pages during grouping.
     * @return Role from group metadata, or null if not set
     */
    public String getRole() {
        if (groupMetadata != null && groupMetadata.containsKey("role")) {
            return (String) groupMetadata.get("role");
        }
        return null;
    }

    /**
     * Set the role of the document owner for this group.
     * @param role Role value (applicant, sponsor, dependant, adviser, or null)
     */
    public void setRole(String role) {
        if (groupMetadata == null) {
            groupMetadata = new HashMap<>();
        }
        if (role != null) {
            groupMetadata.put("role", role);
        }
        else {
            groupMetadata.remove("role");
        }
    }

    /**
     * Get group metadata, creating a new map if null.
     * @return The group metadata map
     */
    public Map<String, Object> getGroupMetadata() {
        return groupMetadata;
    }

    /**
     * Set the group metadata JSON.
     * @param metadata Map containing group metadata
     */
    public void setGroupMetadata(Map<String, Object> metadata) {
        this.groupMetadata = metadata;
    }

    // === Nested Types ===

    /**
     * Check if the group has been confirmed by the user
     */
    public boolean isConfirmed() {
        return status != GroupStatus.DRAFT && confirmedCategory != null;
    }

    // === Helper Methods ===

    /**
     * Check if the group has been merged. Uses mergedDocumentStorageId as the source of
     * truth since merged PDF is stored directly in cloud storage without creating a
     * CaseDocument.
     */
    public boolean isMerged() {
        return mergedDocumentStorageId != null;
    }

    /**
     * Get the number of pages in this group. Prefers totalPages (if set) over counting
     * mappings for performance.
     */
    public int getPageCount() {
        if (totalPages != null && totalPages > 0) {
            return totalPages;
        }
        return getMappingCount();
    }

    /**
     * Check if merge is possible (more than one page). Uses mapping count for accurate
     * page counting.
     */
    public boolean canMerge() {
        return getPageCount() > 1 && status == GroupStatus.DRAFT;
    }

    /**
     * Get page count from mappings (preferred method).
     */
    public int getMappingCount() {
        return pageMappings != null ? pageMappings.size() : 0;
    }

    /**
     * Get confirmed (non-pending) page count from mappings.
     */
    public int getConfirmedMappingCount() {
        if (pageMappings == null) {
            return 0;
        }
        return (int) pageMappings.stream().filter(PageGroupMapping::isConfirmed).count();
    }

    /**
     * Get pending page count from mappings.
     */
    public int getPendingMappingCount() {
        if (pageMappings == null) {
            return 0;
        }
        return (int) pageMappings.stream().filter(PageGroupMapping::isPending).count();
    }

    /**
     * Check if this group has been in a processing state for too long. Used by
     * observer-driven timeout handling in SSE streams. When an SSE client connects, stuck
     * groups are detected and reset immediately, ensuring the observer sees the state
     * transition.
     * @param timeoutMinutes Maximum time allowed in processing state
     * @return true if the group is stuck (processing + exceeded timeout)
     */
    public boolean isProcessingTimedOut(int timeoutMinutes) {
        // Only check groups that are actively processing
        if (status == null || !status.isProcessing()) {
            return false;
        }
        // Use updatedAt as the processing start marker (inherited from
        // BaseAuditableEntity)
        LocalDateTime statusChangedAt = getUpdatedAt();
        if (statusChangedAt == null) {
            return false;
        }
        return statusChangedAt.isBefore(LocalDateTime.now().minusMinutes(timeoutMinutes));
    }

    /**
     * Group status in the classification and merge workflow
     */
    public enum GroupStatus {

        /**
         * Initial state - waiting for user to start classification
         */
        DRAFT("Draft", "Waiting for user confirmation"),

        /**
         * AI classification is running
         */
        CLASSIFYING("Classifying", "AI classification in progress"),

        /**
         * User has merged documents, pending final review before processing
         */
        PENDING_REVIEW("Pending Review", "Merged, awaiting final confirmation"),

        /**
         * Merge completed, merged document created
         */
        MERGED("Merged", "Documents have been merged"),

        /**
         * Document processing workflow is running
         */
        PROCESSING("Processing", "Document workflow running"),

        /**
         * All processing completed successfully
         */
        COMPLETED("Completed", "Processing completed");

        private final String displayName;

        private final String description;

        GroupStatus(String displayName, String description) {
            this.displayName = displayName;
            this.description = description;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }

        /**
         * Check if this status represents an active processing state. SSE connection
         * should stay open while any group is in a processing state.
         */
        public boolean isProcessing() {
            return this == CLASSIFYING || this == PROCESSING;
        }

    }

    /**
     * LLM order suggestion with reasoning for each document
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderSuggestion {

        /**
         * Document ID
         */
        private String documentId;

        /**
         * Suggested position in merge order (1-based)
         */
        private Integer position;

        /**
         * Reasoning for this position (e.g., "January 2025 statement")
         */
        private String reasoning;

        /**
         * Extracted date from document content (e.g., "2025-01")
         */
        private String extractedDate;

    }

}
