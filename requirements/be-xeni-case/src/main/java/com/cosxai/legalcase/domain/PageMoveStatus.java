package com.cosxai.legalcase.domain;

/**
 * Tracks the move status of a page during cross-group drag-drop operations and AI
 * classification workflows.
 *
 * <p>
 * Enables a pending confirmation workflow where pages can be moved between groups with
 * the ability to revert before final confirmation.
 *
 * <p>
 * Note: Intra-group reorder is tracked at the group level (hasOrderChange), not at the
 * page level, to avoid marking all shifted pages.
 */
public enum PageMoveStatus {

    /**
     * Normal state - page is in its confirmed position.
     */
    NONE,

    /**
     * Page has been moved out from this group (placeholder in source group). Displayed as
     * a grayed-out placeholder showing "Moved to [target group]".
     */
    MOVED_OUT,

    /**
     * Page is pending confirmation in target group. Displayed with NEW badge and can be
     * reverted.
     */
    PENDING_IN,

    /**
     * Page is being classified by AI during pre-classification. Manual operations (move,
     * delete, re-classify) should be disabled. Set when PreClassifyStreamHandler starts,
     * cleared when classification completes.
     */
    CLASSIFYING

}
