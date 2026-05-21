package com.cosxai.legalcase.domain;

import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationExecutionType;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.enums.VisaType;
import io.hypersistence.utils.hibernate.type.json.JsonType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Type;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Legal rule entity for storing legal knowledge in RAG-based validation system Supports
 * vector embeddings for semantic search and structured filtering
 */
@Entity
@Table(name = "legal_rules")
@Getter
@Setter
@ToString
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LegalRule extends BaseMultiTenantEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false, length = 500)
    private String ruleTitle;

    @Column(length = 2000)
    private String ruleDescription;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LegalRuleCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ValidationSeverity severity;

    /**
     * How this rule should be validated (code-based vs LLM-based)
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "validation_execution_type", nullable = false)
    @Builder.Default
    private ValidationExecutionType validationExecutionType = ValidationExecutionType.LLM_BASED;

    /**
     * Countries this rule applies to (ISO country codes)
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "applicable_countries")
    @Builder.Default
    private List<String> applicableCountries = new ArrayList<>();

    /**
     * Visa types this rule applies to
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "applicable_visa_types")
    @Builder.Default
    private List<VisaType> applicableVisaTypes = new ArrayList<>();

    /**
     * JSON structure defining validation conditions and logic Example: {"field_path":
     * "passport.expiryDate", "condition": "must_be_valid_for_months", "value": 6}
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb", name = "validation_condition")
    @Builder.Default
    private Map<String, Object> validationCondition = new HashMap<>();

    /**
     * Vector embedding for semantic search (requires pgvector extension) Note: This would
     * typically be a vector type in a real implementation
     */
    @Column(name = "vector_embedding", length = 2000)
    private String vectorEmbedding;

    /**
     * Source authority or organization that defined this rule
     */
    @Column(name = "source_authority", length = 200)
    private String sourceAuthority;

    /**
     * URL or reference to the official source
     */
    @Column(name = "source_reference", length = 500)
    private String sourceReference;

    /**
     * Date when this rule becomes effective
     */
    @Column(name = "effective_date")
    private LocalDate effectiveDate;

    /**
     * Date when this rule expires (null means permanent)
     */
    @Column(name = "expiration_date")
    private LocalDate expirationDate;

    /**
     * Whether this rule is currently active
     */
    @Column(name = "is_active")
    @Builder.Default
    private Boolean isActive = true;

    /**
     * Priority weight for this rule when multiple rules apply
     */
    @Column(name = "priority_weight")
    @Builder.Default
    private Integer priorityWeight = 100;

    /**
     * Additional metadata for this rule
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private Map<String, Object> metadata = new HashMap<>();

    /**
     * Tags for categorization and filtering
     */
    @Type(JsonType.class)
    @Column(columnDefinition = "jsonb")
    @Builder.Default
    private List<String> tags = new ArrayList<>();

    /**
     * Check if this rule is currently valid based on effective and expiration dates
     */
    public boolean isCurrentlyValid() {
        LocalDate now = LocalDate.now();

        if (!Boolean.TRUE.equals(isActive)) {
            return false;
        }

        if (effectiveDate != null && now.isBefore(effectiveDate)) {
            return false;
        }

        if (expirationDate != null && now.isAfter(expirationDate)) {
            return false;
        }

        return true;
    }

    /**
     * Check if this rule applies to a specific country
     */
    public boolean appliesTo(String countryCode) {
        return applicableCountries == null || applicableCountries.isEmpty()
                || applicableCountries.contains(countryCode);
    }

    /**
     * Check if this rule applies to a specific visa type
     */
    public boolean appliesTo(VisaType visaType) {
        return applicableVisaTypes == null || applicableVisaTypes.isEmpty() || applicableVisaTypes.contains(visaType);
    }

    /**
     * Check if this rule applies to both country and visa type
     */
    public boolean appliesTo(String countryCode, VisaType visaType) {
        return appliesTo(countryCode) && appliesTo(visaType);
    }

    /**
     * Get the field path that this rule validates
     */
    public String getValidationFieldPath() {
        if (validationCondition != null) {
            return (String) validationCondition.get("field_path");
        }
        return null;
    }

    /**
     * Get the validation condition type
     */
    public String getValidationConditionType() {
        if (validationCondition != null) {
            return (String) validationCondition.get("condition");
        }
        return null;
    }

    /**
     * Add a tag to this rule
     */
    public void addTag(String tag) {
        if (tags == null) {
            tags = new ArrayList<>();
        }
        if (!tags.contains(tag)) {
            tags.add(tag);
        }
    }

    /**
     * Remove a tag from this rule
     */
    public void removeTag(String tag) {
        if (tags != null) {
            tags.remove(tag);
        }
    }

    /**
     * Check if this rule has a specific tag
     */
    public boolean hasTag(String tag) {
        return tags != null && tags.contains(tag);
    }

}