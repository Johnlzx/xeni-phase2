package com.cosxai.legalcase.repository;

import com.cosxai.legalcase.domain.LegalRule;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.enums.VisaType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Repository interface for LegalRule entities Provides CRUD operations and custom queries
 * for legal rule management
 */
@Repository
public interface LegalRuleRepository extends JpaRepository<LegalRule, String> {

    /**
     * Find legal rules by category
     */
    Page<LegalRule> findByCategory(LegalRuleCategory category, Pageable pageable);

    /**
     * Find legal rules by severity
     */
    Page<LegalRule> findBySeverity(ValidationSeverity severity, Pageable pageable);

    /**
     * Find legal rules by active status
     */
    Page<LegalRule> findByIsActive(Boolean isActive, Pageable pageable);

    /**
     * Search legal rules by title or description (case-insensitive)
     */
    @Query("SELECT lr FROM LegalRule lr WHERE " + "LOWER(lr.ruleTitle) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR "
            + "LOWER(lr.ruleDescription) LIKE LOWER(CONCAT('%', :searchTerm, '%'))")
    Page<LegalRule> searchByTitleOrDescription(@Param("searchTerm") String searchTerm, Pageable pageable);

    /**
     * Find legal rules that apply to specific country
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.applicable_countries IS NULL OR "
            + "lr.applicable_countries @> CAST(:countryJson AS jsonb) " + "ORDER BY lr.created_at DESC",
            countQuery = "SELECT COUNT(*) FROM legal_rules lr WHERE " + "lr.applicable_countries IS NULL OR "
                    + "lr.applicable_countries @> CAST(:countryJson AS jsonb)",
            nativeQuery = true)
    Page<LegalRule> findByApplicableCountry(@Param("countryJson") String countryJson, Pageable pageable);

    /**
     * Find legal rules that apply to specific visa type
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.applicable_visa_types IS NULL OR "
            + "lr.applicable_visa_types @> CAST(:visaTypeJson AS jsonb) " + "ORDER BY lr.created_at DESC",
            countQuery = "SELECT COUNT(*) FROM legal_rules lr WHERE " + "lr.applicable_visa_types IS NULL OR "
                    + "lr.applicable_visa_types @> CAST(:visaTypeJson AS jsonb)",
            nativeQuery = true)
    Page<LegalRule> findByApplicableVisaType(@Param("visaTypeJson") String visaTypeJson, Pageable pageable);

    /**
     * Find currently valid legal rules (active and within date range)
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.is_active = true AND "
            + "(lr.effective_date IS NULL OR lr.effective_date <= :currentDate) AND "
            + "(lr.expiration_date IS NULL OR lr.expiration_date > :currentDate) " + "ORDER BY lr.created_at DESC",
            countQuery = "SELECT COUNT(*) FROM legal_rules lr WHERE " + "lr.is_active = true AND "
                    + "(lr.effective_date IS NULL OR lr.effective_date <= :currentDate) AND "
                    + "(lr.expiration_date IS NULL OR lr.expiration_date > :currentDate)",
            nativeQuery = true)
    Page<LegalRule> findCurrentlyValidRules(@Param("currentDate") LocalDate currentDate, Pageable pageable);

    /**
     * Find legal rules by priority weight range
     */
    Page<LegalRule> findByPriorityWeightBetween(Integer minPriority, Integer maxPriority, Pageable pageable);

    /**
     * Find legal rules that contain specific tag
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.tags @> CAST(:tagJson AS jsonb)", nativeQuery = true)
    List<LegalRule> findByTag(@Param("tagJson") String tagJson);

    /**
     * Count rules by category
     */
    @Query("SELECT lr.category, COUNT(lr) FROM LegalRule lr GROUP BY lr.category")
    List<Object[]> countByCategory();

    /**
     * Count rules by severity
     */
    @Query("SELECT lr.severity, COUNT(lr) FROM LegalRule lr GROUP BY lr.severity")
    List<Object[]> countBySeverity();

    /**
     * Count active vs inactive rules
     */
    Long countByIsActive(Boolean isActive);

    /**
     * Find rules with expiration date approaching (within specified days)
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.is_active = true AND "
            + "lr.expiration_date IS NOT NULL AND " + "lr.expiration_date BETWEEN :currentDate AND :futureDate",
            nativeQuery = true)
    List<LegalRule> findRulesExpiringWithinDays(@Param("currentDate") LocalDate currentDate,
            @Param("futureDate") LocalDate futureDate);

    /**
     * Complex search with multiple filters
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "(:searchTerm IS NULL OR "
            + "  LOWER(lr.rule_title) LIKE LOWER(CONCAT('%', :searchTerm, '%')) OR "
            + "  LOWER(lr.rule_description) LIKE LOWER(CONCAT('%', :searchTerm, '%'))) AND "
            + "(:category IS NULL OR lr.category = CAST(:category AS varchar)) AND "
            + "(:severity IS NULL OR lr.severity = CAST(:severity AS varchar)) AND "
            + "(:isActive IS NULL OR lr.is_active = :isActive) AND "
            + "(:countryJson IS NULL OR lr.applicable_countries IS NULL OR "
            + "  lr.applicable_countries @> CAST(:countryJson AS jsonb)) " + "ORDER BY lr.created_at DESC",
            nativeQuery = true)
    Page<LegalRule> findWithFilters(@Param("searchTerm") String searchTerm, @Param("category") String category,
            @Param("severity") String severity, @Param("isActive") Boolean isActive,
            @Param("countryJson") String countryJson, Pageable pageable);

    /**
     * Find rules by source authority
     */
    Page<LegalRule> findBySourceAuthorityContainingIgnoreCase(String sourceAuthority, Pageable pageable);

    /**
     * Find rules that have validation conditions for specific field path
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE "
            + "jsonb_extract_path_text(lr.validation_condition, 'field_path') = :fieldPath", nativeQuery = true)
    List<LegalRule> findByValidationFieldPath(@Param("fieldPath") String fieldPath);

    /**
     * Find the highest priority weight
     */
    @Query("SELECT COALESCE(MAX(lr.priorityWeight), 0) FROM LegalRule lr")
    Integer findMaxPriorityWeight();

    /**
     * Find legal rules that apply to both specific country and visa type
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.is_active = true AND "
            + "(lr.applicable_countries IS NULL OR " + "  lr.applicable_countries @> CAST(:countryJson AS jsonb)) AND "
            + "(lr.applicable_visa_types IS NULL OR " + "  lr.applicable_visa_types @> CAST(:visaTypeJson AS jsonb))",
            nativeQuery = true)
    List<LegalRule> findApplicableRules(@Param("countryJson") String countryJson,
            @Param("visaTypeJson") String visaTypeJson);

    /**
     * Find all active legal rules (used by LegalKnowledgeRetrievalService)
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.is_active = true AND "
            + "(lr.effective_date IS NULL OR lr.effective_date <= :currentDate) AND "
            + "(lr.expiration_date IS NULL OR lr.expiration_date > :currentDate)", nativeQuery = true)
    List<LegalRule> findAllActiveRules(@Param("currentDate") LocalDate currentDate);

    /**
     * Find legal rules by semantic search (placeholder implementation)
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.is_active = true AND "
            + "(lr.effective_date IS NULL OR lr.effective_date <= :currentDate) AND "
            + "(lr.expiration_date IS NULL OR lr.expiration_date > :currentDate) AND "
            + "(LOWER(lr.rule_title) LIKE LOWER(CONCAT('%', :query, '%')) OR "
            + "LOWER(lr.rule_description) LIKE LOWER(CONCAT('%', :query, '%')))", nativeQuery = true)
    List<LegalRule> findBySemanticSearch(@Param("query") String query, @Param("currentDate") LocalDate currentDate);

    /**
     * Find legal rules by hybrid search
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.is_active = true AND "
            + "(lr.effective_date IS NULL OR lr.effective_date <= :currentDate) AND "
            + "(lr.expiration_date IS NULL OR lr.expiration_date > :currentDate) AND " + "(:query IS NULL OR "
            + " LOWER(lr.rule_title) LIKE LOWER(CONCAT('%', :query, '%')) OR "
            + " LOWER(lr.rule_description) LIKE LOWER(CONCAT('%', :query, '%'))) AND "
            + "(:category IS NULL OR lr.category = :category) AND "
            + "(:visaTypeJson IS NULL OR lr.applicable_visa_types IS NULL OR "
            + " lr.applicable_visa_types @> CAST(:visaTypeJson AS jsonb)) AND "
            + "(:countryJson IS NULL OR lr.applicable_countries IS NULL OR "
            + " lr.applicable_countries @> CAST(:countryJson AS jsonb))", nativeQuery = true)
    List<LegalRule> hybridSearch(@Param("query") String query, @Param("visaTypeJson") String visaTypeJson,
            @Param("countryJson") String countryJson, @Param("category") String category,
            @Param("currentDate") LocalDate currentDate);

    /**
     * Find critical rules for specific context
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.is_active = true AND "
            + "(lr.effective_date IS NULL OR lr.effective_date <= :currentDate) AND "
            + "(lr.expiration_date IS NULL OR lr.expiration_date > :currentDate) AND " + "lr.severity = 'CRITICAL' AND "
            + "(:visaTypeJson IS NULL OR lr.applicable_visa_types IS NULL OR "
            + " lr.applicable_visa_types @> CAST(:visaTypeJson AS jsonb)) AND "
            + "(:countryJson IS NULL OR lr.applicable_countries IS NULL OR "
            + " lr.applicable_countries @> CAST(:countryJson AS jsonb))", nativeQuery = true)
    List<LegalRule> findCriticalRulesForContext(@Param("visaTypeJson") String visaTypeJson,
            @Param("countryJson") String countryJson, @Param("currentDate") LocalDate currentDate);

    /**
     * Find rules by field path
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.is_active = true AND "
            + "(lr.effective_date IS NULL OR lr.effective_date <= :currentDate) AND "
            + "(lr.expiration_date IS NULL OR lr.expiration_date > :currentDate) AND "
            + "jsonb_extract_path_text(lr.validation_condition, 'field_path') = :fieldPath", nativeQuery = true)
    List<LegalRule> findByFieldPath(@Param("fieldPath") String fieldPath, @Param("currentDate") LocalDate currentDate);

    /**
     * Find rules by category and visa type
     */
    @Query(value = "SELECT * FROM legal_rules lr WHERE " + "lr.is_active = true AND "
            + "(lr.effective_date IS NULL OR lr.effective_date <= :currentDate) AND "
            + "(lr.expiration_date IS NULL OR lr.expiration_date > :currentDate) AND " + "lr.category = :category AND "
            + "(:visaTypeJson IS NULL OR lr.applicable_visa_types IS NULL OR "
            + " lr.applicable_visa_types @> CAST(:visaTypeJson AS jsonb))", nativeQuery = true)
    List<LegalRule> findByCategoryAndVisaType(@Param("category") String category,
            @Param("visaTypeJson") String visaTypeJson, @Param("currentDate") LocalDate currentDate);

    /**
     * Find rules by severity (overloaded method for simple severity filtering)
     */
    List<LegalRule> findBySeverity(ValidationSeverity severity);

}