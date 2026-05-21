package com.cosxai.legalcase.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.enums.ValidationStatus;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Type;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Legal validation result entity for storing outcomes of legal rule validations Tracks
 * validation results for specific profile fields against legal requirements
 */
@Entity
@Table(name = "legal_validation_results")
@Getter
@Setter
@ToString
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegalValidationResult extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    /**
     * Profile that was validated
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "profile_id", nullable = false)
    @JsonIgnore
    private Profile profile;

    /**
     * Document that was validated (specific document within the profile)
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "document_id")
    @JsonIgnore
    private CaseDocument document;

    /**
     * Legal rule that was applied
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "legal_rule_id", nullable = false)
    @JsonIgnore
    private LegalRule legalRule;

    /**
     * Specific field path that was validated (e.g., "passport.expiryDate")
     */
    @Column(name = "field_path", length = 500)
    private String fieldPath;

    /**
     * Value that was validated (stored as JSON for flexibility)
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "validated_value")
    private Object validatedValue;

    /**
     * Validation status
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ValidationStatus status;

    /**
     * Validation severity (from the rule, but can be overridden)
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ValidationSeverity severity;

    /**
     * Rule category (from the rule, denormalized for performance)
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LegalRuleCategory category;

    /**
     * Validation message for the user
     */
    @Column(length = 1000)
    private String message;

    /**
     * Detailed explanation of the validation result
     */
    @Column(columnDefinition = "TEXT")
    private String detailedExplanation;

    /**
     * Confidence score of the validation (0.0 to 1.0)
     */
    @Column(name = "confidence_score", precision = 5, scale = 4)
    private BigDecimal confidenceScore;

    /**
     * Recommended actions to resolve validation issues
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "recommended_actions")
    @Builder.Default
    private List<String> recommendedActions = new ArrayList<>();

    /**
     * Additional validation metadata and context
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();

    /**
     * Whether this validation result is still current
     */
    @Column(name = "is_current")
    @Builder.Default
    private Boolean isCurrent = true;

    /**
     * When this validation was performed
     */
    @Column(name = "validated_at")
    private LocalDateTime validatedAt;

    /**
     * Whether this issue has been acknowledged by the user
     */
    @Column(name = "is_acknowledged")
    @Builder.Default
    private Boolean isAcknowledged = false;

    /**
     * When this issue was acknowledged
     */
    @Column(name = "acknowledged_at")
    private LocalDateTime acknowledgedAt;

    /**
     * User who acknowledged this issue
     */
    @Column(name = "acknowledged_by", length = 100)
    private String acknowledgedBy;

    /**
     * Whether this issue has been resolved
     */
    @Column(name = "is_resolved")
    @Builder.Default
    private Boolean isResolved = false;

    /**
     * When this issue was resolved
     */
    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    /**
     * How this issue was resolved
     */
    @Column(name = "resolution_method", length = 500)
    private String resolutionMethod;

    /**
     * Whether this issue has been ignored by the user
     */
    @Column(name = "is_ignored")
    @Builder.Default
    private Boolean isIgnored = false;

    /**
     * Reason why this issue was ignored
     */
    @Column(name = "ignore_reason", length = 1000)
    private String ignoreReason;

    /**
     * User who ignored this issue
     */
    @Column(name = "ignored_by", length = 100)
    private String ignoredBy;

    /**
     * When this issue was ignored
     */
    @Column(name = "ignored_at")
    private LocalDateTime ignoredAt;

    /**
     * Check if this validation result indicates a failure
     */
    public boolean isFailure() {
        return status != null && status.isFailure();
    }

    /**
     * Check if this validation result requires attention
     */
    public boolean requiresAttention() {
        return status != null && status.requiresAttention() && !Boolean.TRUE.equals(isResolved)
                && !Boolean.TRUE.equals(isIgnored);
    }

    /**
     * Check if this is a blocking validation issue
     */
    public boolean isBlocking() {
        return severity != null && severity.isBlocking() && !Boolean.TRUE.equals(isResolved)
                && !Boolean.TRUE.equals(isIgnored);
    }

    /**
     * Mark this validation result as acknowledged
     */
    public void acknowledge(String acknowledgedBy) {
        this.isAcknowledged = true;
        this.acknowledgedAt = LocalDateTime.now();
        this.acknowledgedBy = acknowledgedBy;
    }

    /**
     * Mark this validation result as resolved
     */
    public void resolve(String resolutionMethod) {
        this.isResolved = true;
        this.resolvedAt = LocalDateTime.now();
        this.resolutionMethod = resolutionMethod;
    }

    /**
     * Mark this validation result as ignored
     */
    public void ignore(String ignoreReason, String ignoredBy) {
        this.isIgnored = true;
        this.ignoreReason = ignoreReason;
        this.ignoredBy = ignoredBy;
        this.ignoredAt = LocalDateTime.now();
    }

    /**
     * Check if this validation result has been ignored
     */
    public boolean isIgnored() {
        return Boolean.TRUE.equals(isIgnored);
    }

    /**
     * Add a recommended action
     */
    public void addRecommendedAction(String action) {
        if (recommendedActions == null) {
            recommendedActions = new ArrayList<>();
        }
        if (!recommendedActions.contains(action)) {
            recommendedActions.add(action);
        }
    }

    /**
     * Remove a recommended action
     */
    public void removeRecommendedAction(String action) {
        if (recommendedActions != null) {
            recommendedActions.remove(action);
        }
    }

    /**
     * Get a summary description of this validation result
     */
    public String getSummaryDescription() {
        if (message != null && !message.trim().isEmpty()) {
            return message;
        }

        return String.format("%s validation %s for field %s", category != null ? category.getDisplayName() : "Unknown",
                status != null ? status.getDisplayName().toLowerCase() : "unknown",
                fieldPath != null ? fieldPath : "unknown");
    }

    /**
     * Check if this validation result is still valid (not outdated)
     */
    public boolean isStillValid() {
        return Boolean.TRUE.equals(isCurrent) && validatedAt != null
                && validatedAt.isAfter(LocalDateTime.now().minusDays(30)); // Consider
                                                                           // results
                                                                           // older than
                                                                           // 30 days as
                                                                           // potentially
                                                                           // outdated
    }

}