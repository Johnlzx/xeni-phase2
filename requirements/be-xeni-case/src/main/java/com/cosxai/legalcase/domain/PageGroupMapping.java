package com.cosxai.legalcase.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Maps pages to groups, supporting many-to-many relationships.
 *
 * <p>
 * A page can belong to multiple groups:
 * <ul>
 * <li>Primary group (isPrimary=true): The page's main classification group</li>
 * <li>Secondary groups (isPrimary=false): Compound document references</li>
 * </ul>
 *
 * <p>
 * This replaces the direct ManyToOne relationship (DocumentPage.assignedGroup) to support
 * compound documents where a page appears in both its primary group and a compound group
 * (e.g., "Financial Evidence" containing bank statements and payslips).
 *
 * <p>
 * Cross-group moves are tracked on the mapping level:
 * <ul>
 * <li>NONE: Normal confirmed mapping</li>
 * <li>PENDING: Pending confirmation from cross-group move (new mapping in target
 * group)</li>
 * </ul>
 *
 * <p>
 * Benefits of mapping-level move tracking:
 * <ul>
 * <li>No page duplication for cross-group moves</li>
 * <li>Same page can have pending mapping + original mapping</li>
 * <li>Cleaner revert (just delete pending mapping)</li>
 * <li>True 1:N support</li>
 * </ul>
 */
@Entity
@Table(name = "page_group_mappings", schema = "legalcase")
@Getter
@Setter
@ToString(exclude = { "page", "group", "sourceMapping" })
@EqualsAndHashCode(of = "id")
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageGroupMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    /**
     * The page being mapped to a group.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "page_id", nullable = false)
    private DocumentPage page;

    /**
     * The group the page belongs to.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id", nullable = false)
    private DocumentGroup group;

    /**
     * Position of the page within the group for merge ordering. 0-indexed, maintained
     * during reorder operations.
     */
    @Column(name = "order_index", nullable = false)
    @Builder.Default
    private Integer orderIndex = 0;

    /**
     * Whether this is the page's primary group assignment.
     * <ul>
     * <li>TRUE: This is the page's main classification group</li>
     * <li>FALSE: This is a secondary reference (e.g., compound document)</li>
     * </ul>
     * A page should have exactly one primary mapping.
     */
    @Column(name = "is_primary", nullable = false)
    @Builder.Default
    private Boolean isPrimary = Boolean.TRUE;

    /**
     * Workspace ID for multi-tenant isolation.
     */
    @Column(name = "workspace_id", nullable = false)
    private String workspaceId;

    // === Move Status Fields ===

    /**
     * Move status for pending confirmation workflow.
     * <ul>
     * <li>NONE: Normal confirmed mapping</li>
     * <li>PENDING: Pending confirmation from cross-group move</li>
     * </ul>
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "move_status", nullable = false)
    @Builder.Default
    private PageMoveStatus moveStatus = PageMoveStatus.NONE;

    /**
     * Original order index before move (for round-trip detection). Only set when
     * moveStatus is PENDING. Used to detect when a page is moved back to its original
     * position.
     */
    @Column(name = "previous_order_index")
    private Integer previousOrderIndex;

    /**
     * Reference to the source mapping for pending moves. Points to the original mapping
     * in the source group. Used for revert operations: delete this pending mapping,
     * original remains intact.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_mapping_id")
    private PageGroupMapping sourceMapping;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "created_by")
    private String createdBy;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "updated_by")
    private String updatedBy;

    // === Helper Methods ===

    /**
     * Get the page ID without loading the full page entity.
     */
    public String getPageId() {
        return page != null ? page.getId() : null;
    }

    /**
     * Get the group ID without loading the full group entity.
     */
    public String getGroupId() {
        return group != null ? group.getId() : null;
    }

    /**
     * Check if this is a primary (main) group assignment.
     */
    public boolean isPrimaryMapping() {
        return Boolean.TRUE.equals(isPrimary);
    }

    /**
     * Check if this is a secondary (compound/reference) assignment.
     */
    public boolean isSecondaryMapping() {
        return Boolean.FALSE.equals(isPrimary);
    }

    // === Move Status Helper Methods ===

    /**
     * Check if this mapping is pending confirmation (moved into this group).
     */
    public boolean isPending() {
        return moveStatus == PageMoveStatus.PENDING_IN;
    }

    /**
     * Check if this mapping is moved out (page moved to another group).
     */
    public boolean isMovedOut() {
        return moveStatus == PageMoveStatus.MOVED_OUT;
    }

    /**
     * Check if this mapping is confirmed (normal state).
     */
    public boolean isConfirmed() {
        return moveStatus == PageMoveStatus.NONE;
    }

    /**
     * Check if this mapping can be reverted. Only PENDING_IN mappings with a source
     * mapping can be reverted.
     */
    public boolean canRevert() {
        return moveStatus == PageMoveStatus.PENDING_IN && sourceMapping != null;
    }

    /**
     * Get the source mapping ID without loading the entity.
     */
    public String getSourceMappingId() {
        return sourceMapping != null ? sourceMapping.getId() : null;
    }

    /**
     * Mark this mapping as pending (for cross-group moves - target group).
     * @param source The original mapping in the source group
     * @param originalOrderIndex The order index in the source group (for round-trip
     * detection)
     */
    public void markAsPending(PageGroupMapping source, Integer originalOrderIndex) {
        this.moveStatus = PageMoveStatus.PENDING_IN;
        this.sourceMapping = source;
        this.previousOrderIndex = originalOrderIndex;
    }

    /**
     * Mark this mapping as moved out (for cross-group moves - source group).
     */
    public void markAsMovedOut() {
        this.moveStatus = PageMoveStatus.MOVED_OUT;
    }

    /**
     * Confirm this mapping (clear pending status).
     */
    public void confirm() {
        this.moveStatus = PageMoveStatus.NONE;
        this.sourceMapping = null;
        this.previousOrderIndex = null;
    }

}
