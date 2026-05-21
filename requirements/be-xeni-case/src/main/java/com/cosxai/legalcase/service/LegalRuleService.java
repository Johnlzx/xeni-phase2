package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.LegalRule;
import com.cosxai.legalcase.dto.*;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

/**
 * Service interface for Legal Rule management Provides business logic for CRUD
 * operations, validation, and rule processing
 */
public interface LegalRuleService {

    /**
     * Create a new legal rule
     * @param request Legal rule creation request
     * @return Created legal rule response
     */
    LegalRuleResponse createLegalRule(LegalRuleRequest request);

    /**
     * Update an existing legal rule
     * @param id Legal rule ID
     * @param request Legal rule update request
     * @return Updated legal rule response
     */
    LegalRuleResponse updateLegalRule(String id, LegalRuleRequest request);

    /**
     * Get legal rule by ID
     * @param id Legal rule ID
     * @return Legal rule response
     */
    Optional<LegalRuleResponse> getLegalRuleById(String id);

    /**
     * Delete legal rule by ID
     * @param id Legal rule ID
     */
    void deleteLegalRule(String id);

    /**
     * Get all legal rules with pagination
     * @param pageable Pagination parameters
     * @return Page of legal rules
     */
    Page<LegalRuleResponse> getAllLegalRules(Pageable pageable);

    /**
     * Search legal rules with filters
     * @param searchTerm Search term (optional)
     * @param category Category filter (optional)
     * @param severity Severity filter (optional)
     * @param isActive Active status filter (optional)
     * @param countryCode Country filter (optional)
     * @param pageable Pagination parameters
     * @return Page of filtered legal rules
     */
    Page<LegalRuleResponse> searchLegalRules(String searchTerm, LegalRuleCategory category, ValidationSeverity severity,
            Boolean isActive, String countryCode, Pageable pageable);

    /**
     * Get legal rules by category
     * @param category Legal rule category
     * @param pageable Pagination parameters
     * @return Page of legal rules
     */
    Page<LegalRuleResponse> getLegalRulesByCategory(LegalRuleCategory category, Pageable pageable);

    /**
     * Get legal rules by severity
     * @param severity Validation severity
     * @param pageable Pagination parameters
     * @return Page of legal rules
     */
    Page<LegalRuleResponse> getLegalRulesBySeverity(ValidationSeverity severity, Pageable pageable);

    /**
     * Get active legal rules
     * @param pageable Pagination parameters
     * @return Page of active legal rules
     */
    Page<LegalRuleResponse> getActiveLegalRules(Pageable pageable);

    /**
     * Get currently valid legal rules (active and within date range)
     * @param pageable Pagination parameters
     * @return Page of currently valid legal rules
     */
    Page<LegalRuleResponse> getCurrentlyValidRules(Pageable pageable);

    /**
     * Get legal rules applicable to specific country and visa type
     * @param countryCode Country code
     * @param visaType Visa type
     * @return List of applicable legal rules
     */
    List<LegalRuleResponse> getApplicableRules(String countryCode, String visaType);

    /**
     * Validate data against a specific legal rule
     * @param ruleId Legal rule ID
     * @param request Validation request with test data
     * @return Validation result
     */
    List<LegalRuleValidationResponse> validateAgainstRule(String ruleId, LegalRuleValidationRequest request);

    /**
     * Validate data against all applicable rules
     * @param countryCode Country code
     * @param visaType Visa type
     * @param request Validation request with test data
     * @return List of validation results
     */
    List<LegalRuleValidationResponse> validateAgainstApplicableRules(String countryCode, String visaType,
            LegalRuleValidationRequest request);

    /**
     * Get legal rule statistics
     * @return Legal rule statistics
     */
    LegalRuleStatisticsResponse getLegalRuleStatistics();

    /**
     * Activate a legal rule
     * @param id Legal rule ID
     * @return Updated legal rule response
     */
    LegalRuleResponse activateLegalRule(String id);

    /**
     * Deactivate a legal rule
     * @param id Legal rule ID
     * @return Updated legal rule response
     */
    LegalRuleResponse deactivateLegalRule(String id);

    /**
     * Get legal rules by tag
     * @param tag Tag to search for
     * @return List of legal rules with the tag
     */
    List<LegalRuleResponse> getLegalRulesByTag(String tag);

    /**
     * Get legal rules expiring within specified days
     * @param days Number of days
     * @return List of legal rules expiring within the timeframe
     */
    List<LegalRuleResponse> getLegalRulesExpiringWithinDays(int days);

    /**
     * Bulk update legal rules
     * @param ids List of legal rule IDs
     * @param request Bulk update request
     * @return List of updated legal rule responses
     */
    List<LegalRuleResponse> bulkUpdateLegalRules(List<String> ids, LegalRuleRequest request);

    /**
     * Export legal rules
     * @param format Export format (JSON, CSV, etc.)
     * @return Exported data as byte array
     */
    byte[] exportLegalRules(String format);

    /**
     * Import legal rules
     * @param data Imported data
     * @param format Import format
     * @return List of imported legal rule responses
     */
    List<LegalRuleResponse> importLegalRules(byte[] data, String format);

    /**
     * Convert LegalRule entity to response DTO
     * @param legalRule Legal rule entity
     * @return Legal rule response DTO
     */
    LegalRuleResponse convertToResponse(LegalRule legalRule);

    /**
     * Convert request DTO to LegalRule entity
     * @param request Legal rule request DTO
     * @return Legal rule entity
     */
    LegalRule convertFromRequest(LegalRuleRequest request);

}