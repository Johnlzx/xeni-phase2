package com.cosxai.legalcase.domain;

import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Type;

import java.util.Map;

/**
 * Entity representing a case activity. Used to track all case-related activities
 * including: - Case lifecycle (creation, activation, status changes) - Document
 * processing events - Profile updates - Validation issues - Team assignments
 *
 * Supports SSE streaming for real-time updates and provides audit trail.
 */
@Entity
@Table(name = "case_activities")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class CaseActivity extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    /**
     * The case ID this activity belongs to
     */
    @Column(name = "case_id", nullable = false, length = 36)
    private String caseId;

    /**
     * The document ID this activity relates to. NULL for case-level activities
     */
    @Column(name = "document_id", length = 36)
    private String documentId;

    /**
     * Type of activity
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 50)
    private ActivityType activityType;

    /**
     * Previous status before the change (for status change activities)
     */
    @Column(name = "previous_status", length = 50)
    private String previousStatus;

    /**
     * Current status after the change
     */
    @Column(name = "current_status", length = 50)
    private String currentStatus;

    /**
     * Processing stage: CLASSIFICATION, OCR_PROCESSING, VALIDATING, PROFILE_CONSOLIDATING
     */
    @Column(name = "stage", length = 50)
    private String stage;

    /**
     * Progress percentage (0-100)
     */
    @Column(name = "progress")
    private Integer progress;

    /**
     * Human-readable message describing the activity
     */
    @Column(name = "message", columnDefinition = "TEXT")
    private String message;

    /**
     * Additional activity metadata as JSON
     */
    @Type(JsonType.class)
    @Column(name = "metadata", columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    /**
     * Target resource type (CASE, DOCUMENT, PROFILE, VALIDATION_ISSUE)
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 50)
    private TargetType targetType;

    /**
     * ID of the target resource
     */
    @Column(name = "target_id", length = 36)
    private String targetId;

    /**
     * Member ID of the actor who performed the action
     */
    @Column(name = "actor_member_id", length = 36)
    private String actorMemberId;

    /**
     * Display name of the actor
     */
    @Column(name = "actor_name", length = 255)
    private String actorName;

    /**
     * Activity types for case tracking
     */
    public enum ActivityType {

        // ==================== Case Lifecycle ====================
        /**
         * Case was created
         */
        CASE_CREATED,

        /**
         * Case was activated
         */
        CASE_ACTIVATED,

        /**
         * Case details were updated
         */
        CASE_UPDATED,

        /**
         * Case status changed
         */
        CASE_STATUS_CHANGED,

        /**
         * Case was deleted
         */
        CASE_DELETED,

        // ==================== Document Processing ====================
        /**
         * Case processing batch started (case-level activity)
         */
        CASE_PROCESSING_STARTED,

        /**
         * Individual document processing started
         */
        DOCUMENT_PROCESSING_STARTED,

        /**
         * Document status changed (e.g., SUBMITTED -> OCR_PROCESSING)
         */
        DOCUMENT_STATUS_CHANGED,

        /**
         * Individual document processing completed successfully
         */
        DOCUMENT_PROCESSING_COMPLETED,

        /**
         * Individual document processing failed
         */
        DOCUMENT_PROCESSING_FAILED,

        /**
         * All documents in the case have been processed (case-level activity)
         */
        CASE_PROCESSING_COMPLETED,

        // ==================== Document Management ====================
        /**
         * Document was uploaded
         */
        DOCUMENT_UPLOADED,

        /**
         * Document was deleted
         */
        DOCUMENT_DELETED,

        // ==================== Profile ====================
        /**
         * Profile field was updated
         */
        PROFILE_FIELD_UPDATED,

        /**
         * Profile was consolidated from documents
         */
        PROFILE_CONSOLIDATED,

        // ==================== Validation ====================
        /**
         * Validation issue was detected
         */
        VALIDATION_ISSUE_DETECTED,

        /**
         * Validation issue was resolved
         */
        VALIDATION_ISSUE_RESOLVED,

        /**
         * Validation issue was marked as ignored
         */
        VALIDATION_ISSUE_IGNORED,

        // ==================== Team Assignment ====================
        /**
         * Advisor was assigned to the case
         */
        ADVISOR_ASSIGNED,

        /**
         * Assistant was assigned to the case
         */
        ASSISTANT_ASSIGNED

    }

    /**
     * Target resource types
     */
    public enum TargetType {

        /**
         * Target is the case itself
         */
        CASE,

        /**
         * Target is a document
         */
        DOCUMENT,

        /**
         * Target is a profile
         */
        PROFILE,

        /**
         * Target is a validation issue
         */
        VALIDATION_ISSUE

    }

    /**
     * Processing stages for progress tracking
     */
    public static final class Stage {

        private Stage() {
            // Utility class
        }

        public static final String IDLE = "IDLE";

        public static final String CLASSIFICATION = "CLASSIFICATION";

        public static final String OCR_PROCESSING = "OCR_PROCESSING";

        public static final String VALIDATING = "VALIDATING";

        public static final String PROFILE_CONSOLIDATING = "PROFILE_CONSOLIDATING";

        public static final String COMPLETED = "COMPLETED";

        public static final String FAILED = "FAILED";

    }

}
