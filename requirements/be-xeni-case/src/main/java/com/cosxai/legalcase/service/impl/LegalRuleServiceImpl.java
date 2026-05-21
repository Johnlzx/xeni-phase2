package com.cosxai.legalcase.service.impl;

import com.cosxai.legalcase.domain.LegalRule;
import com.cosxai.legalcase.dto.*;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.repository.LegalRuleRepository;
import com.cosxai.legalcase.service.LegalRuleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service implementation for Legal Rule management Provides business logic for CRUD
 * operations, validation, and rule processing
 */
@Service
@Slf4j
@RequiredArgsConstructor
@Transactional
public class LegalRuleServiceImpl implements LegalRuleService {

    private final LegalRuleRepository legalRuleRepository;

    @Override
    public LegalRuleResponse createLegalRule(LegalRuleRequest request) {
        log.info("Creating new legal rule: {}", request.getRuleTitle());

        LegalRule legalRule = convertFromRequest(request);
        legalRule.setCreatedAt(LocalDateTime.now());
        legalRule.setUpdatedAt(LocalDateTime.now());

        LegalRule savedRule = legalRuleRepository.save(legalRule);

        log.info("Legal rule created successfully with ID: {}", savedRule.getId());
        return convertToResponse(savedRule);
    }

    @Override
    public LegalRuleResponse updateLegalRule(String id, LegalRuleRequest request) {
        log.info("Updating legal rule with ID: {}", id);

        LegalRule existingRule = legalRuleRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Legal rule not found with ID: " + id));

        // Update fields from request
        updateRuleFromRequest(existingRule, request);
        existingRule.setUpdatedAt(LocalDateTime.now());

        LegalRule savedRule = legalRuleRepository.save(existingRule);

        log.info("Legal rule updated successfully with ID: {}", savedRule.getId());
        return convertToResponse(savedRule);
    }

    @Override
    public Optional<LegalRuleResponse> getLegalRuleById(String id) {
        log.debug("Getting legal rule by ID: {}", id);

        return legalRuleRepository.findById(id).map(this::convertToResponse);
    }

    @Override
    public void deleteLegalRule(String id) {
        log.info("Deleting legal rule with ID: {}", id);

        if (!legalRuleRepository.existsById(id)) {
            throw new RuntimeException("Legal rule not found with ID: " + id);
        }

        legalRuleRepository.deleteById(id);
        log.info("Legal rule deleted successfully with ID: {}", id);
    }

    @Override
    public Page<LegalRuleResponse> getAllLegalRules(Pageable pageable) {
        log.debug("Getting all legal rules with pagination: {}", pageable);

        return legalRuleRepository.findAll(pageable).map(this::convertToResponse);
    }

    @Override
    public Page<LegalRuleResponse> searchLegalRules(String searchTerm, LegalRuleCategory category,
            ValidationSeverity severity, Boolean isActive, String countryCode, Pageable pageable) {
        log.debug("Searching legal rules with filters - term: {}, category: {}, severity: {}, active: {}, country: {}",
                searchTerm, category, severity, isActive, countryCode);

        // Convert parameters to the format expected by native query
        String categoryStr = category != null ? category.name() : null;
        String severityStr = severity != null ? severity.name() : null;
        String countryJson = countryCode != null ? "[\"" + countryCode + "\"]" : null;

        // Create a pageable without sorting to avoid conflicts with native SQL ORDER BY
        Pageable unsortedPageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        return legalRuleRepository
            .findWithFilters(searchTerm, categoryStr, severityStr, isActive, countryJson, unsortedPageable)
            .map(this::convertToResponse);
    }

    @Override
    public Page<LegalRuleResponse> getLegalRulesByCategory(LegalRuleCategory category, Pageable pageable) {
        log.debug("Getting legal rules by category: {}", category);

        return legalRuleRepository.findByCategory(category, pageable).map(this::convertToResponse);
    }

    @Override
    public Page<LegalRuleResponse> getLegalRulesBySeverity(ValidationSeverity severity, Pageable pageable) {
        log.debug("Getting legal rules by severity: {}", severity);

        return legalRuleRepository.findBySeverity(severity, pageable).map(this::convertToResponse);
    }

    @Override
    public Page<LegalRuleResponse> getActiveLegalRules(Pageable pageable) {
        log.debug("Getting active legal rules");

        return legalRuleRepository.findByIsActive(true, pageable).map(this::convertToResponse);
    }

    @Override
    public Page<LegalRuleResponse> getCurrentlyValidRules(Pageable pageable) {
        log.debug("Getting currently valid legal rules");

        // Create a pageable without sorting to avoid conflicts with native SQL ORDER BY
        Pageable unsortedPageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        return legalRuleRepository.findCurrentlyValidRules(LocalDate.now(), unsortedPageable)
            .map(this::convertToResponse);
    }

    @Override
    public List<LegalRuleResponse> getApplicableRules(String countryCode, String visaType) {
        log.debug("Getting applicable rules for country: {} and visa type: {}", countryCode, visaType);

        // Convert parameters to JSON format for native query
        String countryJson = countryCode != null ? "[\"" + countryCode + "\"]" : null;
        String visaTypeJson = visaType != null ? "[\"" + visaType + "\"]" : null;

        return legalRuleRepository.findApplicableRules(countryJson, visaTypeJson)
            .stream()
            .map(this::convertToResponse)
            .collect(Collectors.toList());
    }

    @Override
    public List<LegalRuleValidationResponse> validateAgainstRule(String ruleId, LegalRuleValidationRequest request) {
        log.debug("Validating data against rule: {}", ruleId);

        LegalRule rule = legalRuleRepository.findById(ruleId)
            .orElseThrow(() -> new RuntimeException("Legal rule not found with ID: " + ruleId));

        return validateDataAgainstRule(rule, request);
    }

    @Override
    public List<LegalRuleValidationResponse> validateAgainstApplicableRules(String countryCode, String visaType,
            LegalRuleValidationRequest request) {
        log.debug("Validating data against applicable rules for country: {} and visa type: {}", countryCode, visaType);

        List<LegalRule> applicableRules = legalRuleRepository.findApplicableRules(countryCode, visaType);

        return applicableRules.stream()
            .flatMap(rule -> validateDataAgainstRule(rule, request).stream())
            .collect(Collectors.toList());
    }

    @Override
    public LegalRuleStatisticsResponse getLegalRuleStatistics() {
        log.debug("Getting legal rule statistics");

        long totalRules = legalRuleRepository.count();
        long activeRules = legalRuleRepository.countByIsActive(true);
        long inactiveRules = totalRules - activeRules;

        // Count by severity
        List<Object[]> severityCounts = legalRuleRepository.countBySeverity();
        Map<String, Long> severityMap = severityCounts.stream()
            .collect(Collectors.toMap(arr -> arr[0].toString(), arr -> (Long) arr[1]));

        // Count by category
        List<Object[]> categoryCounts = legalRuleRepository.countByCategory();
        Map<String, Long> categoryMap = categoryCounts.stream()
            .collect(Collectors.toMap(arr -> arr[0].toString(), arr -> (Long) arr[1]));

        // Calculate expiring rules
        LocalDate now = LocalDate.now();
        LocalDate thirtyDaysFromNow = now.plusDays(30);
        List<LegalRule> expiringRules = legalRuleRepository.findRulesExpiringWithinDays(now, thirtyDaysFromNow);

        // Calculate statistics
        List<LegalRule> allRules = legalRuleRepository.findAll();
        OptionalDouble avgPriority = allRules.stream()
            .mapToInt(rule -> rule.getPriorityWeight() != null ? rule.getPriorityWeight() : 100)
            .average();

        Integer maxPriority = legalRuleRepository.findMaxPriorityWeight();

        // Count unique countries and visa types
        Set<String> uniqueCountries = allRules.stream()
            .filter(rule -> rule.getApplicableCountries() != null)
            .flatMap(rule -> rule.getApplicableCountries().stream())
            .collect(Collectors.toSet());

        Set<String> uniqueVisaTypes = allRules.stream()
            .filter(rule -> rule.getApplicableVisaTypes() != null)
            .flatMap(rule -> rule.getApplicableVisaTypes().stream())
            .map(Enum::toString)
            .collect(Collectors.toSet());

        return LegalRuleStatisticsResponse.builder()
            .total(totalRules)
            .active(activeRules)
            .inactive(inactiveRules)
            .critical(severityMap.getOrDefault("CRITICAL", 0L))
            .high(severityMap.getOrDefault("HIGH", 0L))
            .medium(severityMap.getOrDefault("MEDIUM", 0L))
            .low(severityMap.getOrDefault("LOW", 0L))
            .info(severityMap.getOrDefault("INFO", 0L))
            .countries(uniqueCountries.size())
            .visaTypes(uniqueVisaTypes.size())
            .rulesByCategory(categoryMap)
            .rulesBySeverity(severityMap)
            .expiringWithin30Days((long) expiringRules.size())
            .withoutExpirationDate(allRules.stream().mapToLong(rule -> rule.getExpirationDate() == null ? 1 : 0).sum())
            .averagePriorityWeight(avgPriority.orElse(0.0))
            .maxPriorityWeight(maxPriority != null ? maxPriority : 0)
            .minPriorityWeight(allRules.stream()
                .mapToInt(rule -> rule.getPriorityWeight() != null ? rule.getPriorityWeight() : 100)
                .min()
                .orElse(0))
            .build();
    }

    @Override
    public LegalRuleResponse activateLegalRule(String id) {
        log.info("Activating legal rule with ID: {}", id);

        LegalRule rule = legalRuleRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Legal rule not found with ID: " + id));

        rule.setIsActive(true);
        rule.setUpdatedAt(LocalDateTime.now());

        LegalRule savedRule = legalRuleRepository.save(rule);
        return convertToResponse(savedRule);
    }

    @Override
    public LegalRuleResponse deactivateLegalRule(String id) {
        log.info("Deactivating legal rule with ID: {}", id);

        LegalRule rule = legalRuleRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Legal rule not found with ID: " + id));

        rule.setIsActive(false);
        rule.setUpdatedAt(LocalDateTime.now());

        LegalRule savedRule = legalRuleRepository.save(rule);
        return convertToResponse(savedRule);
    }

    @Override
    public List<LegalRuleResponse> getLegalRulesByTag(String tag) {
        log.debug("Getting legal rules by tag: {}", tag);

        // Convert tag to JSON format for native query
        String tagJson = "[\"" + tag + "\"]";

        return legalRuleRepository.findByTag(tagJson)
            .stream()
            .map(this::convertToResponse)
            .collect(Collectors.toList());
    }

    @Override
    public List<LegalRuleResponse> getLegalRulesExpiringWithinDays(int days) {
        log.debug("Getting legal rules expiring within {} days", days);

        LocalDate now = LocalDate.now();
        LocalDate futureDate = now.plusDays(days);

        return legalRuleRepository.findRulesExpiringWithinDays(now, futureDate)
            .stream()
            .map(this::convertToResponse)
            .collect(Collectors.toList());
    }

    @Override
    public List<LegalRuleResponse> bulkUpdateLegalRules(List<String> ids, LegalRuleRequest request) {
        log.info("Bulk updating {} legal rules", ids.size());

        List<LegalRule> rules = legalRuleRepository.findAllById(ids);

        for (LegalRule rule : rules) {
            updateRuleFromRequest(rule, request);
            rule.setUpdatedAt(LocalDateTime.now());
        }

        List<LegalRule> savedRules = legalRuleRepository.saveAll(rules);

        return savedRules.stream().map(this::convertToResponse).collect(Collectors.toList());
    }

    @Override
    public byte[] exportLegalRules(String format) {
        log.info("Exporting legal rules in format: {}", format);

        List<LegalRule> allRules = legalRuleRepository.findAll();

        // Basic JSON export implementation
        if ("JSON".equalsIgnoreCase(format)) {
            // Simple JSON serialization (you might want to use a proper JSON library)
            StringBuilder json = new StringBuilder("[");
            for (int i = 0; i < allRules.size(); i++) {
                if (i > 0)
                    json.append(",");
                // Add basic JSON representation
                json.append("{\"id\":\"").append(allRules.get(i).getId()).append("\"}");
            }
            json.append("]");
            return json.toString().getBytes();
        }

        throw new RuntimeException("Unsupported export format: " + format);
    }

    @Override
    public List<LegalRuleResponse> importLegalRules(byte[] data, String format) {
        log.info("Importing legal rules from format: {}", format);

        // Basic implementation - you would implement proper parsing logic here
        throw new RuntimeException("Import functionality not yet implemented for format: " + format);
    }

    @Override
    public LegalRuleResponse convertToResponse(LegalRule legalRule) {
        if (legalRule == null) {
            return null;
        }

        return LegalRuleResponse.builder()
            .id(legalRule.getId())
            .ruleTitle(legalRule.getRuleTitle())
            .ruleDescription(legalRule.getRuleDescription())
            .category(legalRule.getCategory())
            .severity(legalRule.getSeverity())
            .applicableCountries(legalRule.getApplicableCountries())
            .applicableVisaTypes(legalRule.getApplicableVisaTypes())
            .validationCondition(legalRule.getValidationCondition())
            .sourceAuthority(legalRule.getSourceAuthority())
            .sourceReference(legalRule.getSourceReference())
            .effectiveDate(legalRule.getEffectiveDate())
            .expirationDate(legalRule.getExpirationDate())
            .isActive(legalRule.getIsActive())
            .priorityWeight(legalRule.getPriorityWeight())
            .metadata(legalRule.getMetadata())
            .tags(legalRule.getTags())
            .vectorEmbedding(legalRule.getVectorEmbedding())
            .createdAt(legalRule.getCreatedAt())
            .updatedAt(legalRule.getUpdatedAt())
            .createdBy(legalRule.getCreatedBy())
            .updatedBy(legalRule.getUpdatedBy())
            .currentlyValid(legalRule.isCurrentlyValid())
            .validationFieldPath(legalRule.getValidationFieldPath())
            .validationConditionType(legalRule.getValidationConditionType())
            .build();
    }

    @Override
    public LegalRule convertFromRequest(LegalRuleRequest request) {
        if (request == null) {
            return null;
        }

        return LegalRule.builder()
            .ruleTitle(request.getRuleTitle())
            .ruleDescription(request.getRuleDescription())
            .category(request.getCategory())
            .severity(request.getSeverity())
            .applicableCountries(request.getApplicableCountries() != null
                    ? new ArrayList<>(request.getApplicableCountries()) : new ArrayList<>())
            .applicableVisaTypes(request.getApplicableVisaTypes() != null
                    ? new ArrayList<>(request.getApplicableVisaTypes()) : new ArrayList<>())
            .validationCondition(request.getValidationCondition() != null
                    ? new HashMap<>(request.getValidationCondition()) : new HashMap<>())
            .sourceAuthority(request.getSourceAuthority())
            .sourceReference(request.getSourceReference())
            .effectiveDate(request.getEffectiveDate())
            .expirationDate(request.getExpirationDate())
            .isActive(request.getIsActive() != null ? request.getIsActive() : true)
            .priorityWeight(request.getPriorityWeight() != null ? request.getPriorityWeight() : 100)
            .metadata(request.getMetadata() != null ? new HashMap<>(request.getMetadata()) : new HashMap<>())
            .tags(request.getTags() != null ? new ArrayList<>(request.getTags()) : new ArrayList<>())
            .build();
    }

    /**
     * Update existing rule with new values from request
     */
    private void updateRuleFromRequest(LegalRule existingRule, LegalRuleRequest request) {
        if (request.getRuleTitle() != null) {
            existingRule.setRuleTitle(request.getRuleTitle());
        }
        if (request.getRuleDescription() != null) {
            existingRule.setRuleDescription(request.getRuleDescription());
        }
        if (request.getCategory() != null) {
            existingRule.setCategory(request.getCategory());
        }
        if (request.getSeverity() != null) {
            existingRule.setSeverity(request.getSeverity());
        }
        if (request.getApplicableCountries() != null) {
            existingRule.setApplicableCountries(new ArrayList<>(request.getApplicableCountries()));
        }
        if (request.getApplicableVisaTypes() != null) {
            existingRule.setApplicableVisaTypes(new ArrayList<>(request.getApplicableVisaTypes()));
        }
        if (request.getValidationCondition() != null) {
            existingRule.setValidationCondition(new HashMap<>(request.getValidationCondition()));
        }
        if (request.getSourceAuthority() != null) {
            existingRule.setSourceAuthority(request.getSourceAuthority());
        }
        if (request.getSourceReference() != null) {
            existingRule.setSourceReference(request.getSourceReference());
        }
        if (request.getEffectiveDate() != null) {
            existingRule.setEffectiveDate(request.getEffectiveDate());
        }
        if (request.getExpirationDate() != null) {
            existingRule.setExpirationDate(request.getExpirationDate());
        }
        if (request.getIsActive() != null) {
            existingRule.setIsActive(request.getIsActive());
        }
        if (request.getPriorityWeight() != null) {
            existingRule.setPriorityWeight(request.getPriorityWeight());
        }
        if (request.getMetadata() != null) {
            existingRule.setMetadata(new HashMap<>(request.getMetadata()));
        }
        if (request.getTags() != null) {
            existingRule.setTags(new ArrayList<>(request.getTags()));
        }
    }

    /**
     * Validate data against a specific legal rule
     */
    private List<LegalRuleValidationResponse> validateDataAgainstRule(LegalRule rule,
            LegalRuleValidationRequest request) {
        List<LegalRuleValidationResponse> results = new ArrayList<>();

        try {
            Map<String, Object> validationCondition = rule.getValidationCondition();
            if (validationCondition == null || validationCondition.isEmpty()) {
                // No validation condition specified
                results.add(createValidationResponse(rule, true, "No validation condition specified", null, null));
                return results;
            }

            String fieldPath = (String) validationCondition.get("field_path");
            String condition = (String) validationCondition.get("condition");
            Object expectedValue = validationCondition.get("value");

            if (fieldPath == null || condition == null) {
                results.add(createValidationResponse(rule, false, "Invalid validation condition configuration", null,
                        "Field path and condition must be specified"));
                return results;
            }

            // Extract value from test data using field path
            Object extractedValue = extractValueFromPath(request.getTestData(), fieldPath);

            // Perform validation based on condition type
            boolean isValid = performValidation(condition, extractedValue, expectedValue, request.getContext());

            String message = isValid
                    ? String.format("Field '%s' passes validation for condition '%s'", fieldPath, condition)
                    : String.format("Field '%s' fails validation for condition '%s'", fieldPath, condition);

            LegalRuleValidationResponse response = createValidationResponse(rule, isValid, message, extractedValue,
                    fieldPath);
            response.setExpectedCondition(String.format("%s: %s", condition, expectedValue));

            results.add(response);

        }
        catch (Exception e) {
            log.error("Error validating data against rule {}: {}", rule.getId(), e.getMessage(), e);
            results.add(createValidationResponse(rule, false, "Validation error: " + e.getMessage(), null, null));
        }

        return results;
    }

    /**
     * Create a validation response
     */
    private LegalRuleValidationResponse createValidationResponse(LegalRule rule, boolean valid, String message,
            Object extractedValue, String fieldPath) {
        return LegalRuleValidationResponse.builder()
            .valid(valid)
            .message(message)
            .ruleId(rule.getId())
            .ruleTitle(rule.getRuleTitle())
            .severity(rule.getSeverity() != null ? rule.getSeverity().toString() : null)
            .fieldPath(fieldPath)
            .extractedValue(extractedValue)
            .validatedAt(LocalDateTime.now())
            .errors(valid ? null : List.of(message))
            .warnings(new ArrayList<>())
            .additionalInfo(new HashMap<>())
            .build();
    }

    /**
     * Extract value from nested object using dot-notation path
     */
    private Object extractValueFromPath(Map<String, Object> data, String path) {
        if (data == null || path == null) {
            return null;
        }

        String[] pathParts = path.split("\\.");
        Object current = data;

        for (String part : pathParts) {
            if (current instanceof Map) {
                current = ((Map<?, ?>) current).get(part);
            }
            else {
                return null;
            }
        }

        return current;
    }

    /**
     * Perform validation based on condition type
     */
    private boolean performValidation(String condition, Object extractedValue, Object expectedValue,
            Map<String, Object> context) {
        if (extractedValue == null) {
            return "optional".equals(condition);
        }

        switch (condition.toLowerCase()) {
            case "required":
                return extractedValue != null;

            case "must_be_valid_for_months":
                return validateDateMonths(extractedValue, expectedValue, context);

            case "minimum_age":
                return validateMinimumAge(extractedValue, expectedValue, context);

            case "maximum_age":
                return validateMaximumAge(extractedValue, expectedValue, context);

            case "minimum_amount":
                return validateMinimumAmount(extractedValue, expectedValue);

            case "valid_format":
                return validateFormat(extractedValue, expectedValue);

            case "date_range":
                return validateDateRange(extractedValue, expectedValue, context);

            default:
                log.warn("Unknown validation condition: {}", condition);
                return false;
        }
    }

    /**
     * Validate that a date is valid for specified number of months
     */
    private boolean validateDateMonths(Object dateValue, Object monthsValue, Map<String, Object> context) {
        try {
            if (!(monthsValue instanceof Number)) {
                return false;
            }

            LocalDate date = parseDate(dateValue);
            if (date == null) {
                return false;
            }

            LocalDate referenceDate = LocalDate.now();
            if (context != null && context.containsKey("currentDate")) {
                referenceDate = parseDate(context.get("currentDate"));
            }

            long monthsBetween = ChronoUnit.MONTHS.between(referenceDate, date);
            return monthsBetween >= ((Number) monthsValue).longValue();

        }
        catch (Exception e) {
            log.error("Error validating date months: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Validate minimum age
     */
    private boolean validateMinimumAge(Object birthDateValue, Object minAgeValue, Map<String, Object> context) {
        try {
            if (!(minAgeValue instanceof Number)) {
                return false;
            }

            LocalDate birthDate = parseDate(birthDateValue);
            if (birthDate == null) {
                return false;
            }

            LocalDate referenceDate = LocalDate.now();
            if (context != null && context.containsKey("currentDate")) {
                referenceDate = parseDate(context.get("currentDate"));
            }

            long years = ChronoUnit.YEARS.between(birthDate, referenceDate);
            return years >= ((Number) minAgeValue).longValue();

        }
        catch (Exception e) {
            log.error("Error validating minimum age: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Validate maximum age
     */
    private boolean validateMaximumAge(Object birthDateValue, Object maxAgeValue, Map<String, Object> context) {
        try {
            if (!(maxAgeValue instanceof Number)) {
                return false;
            }

            LocalDate birthDate = parseDate(birthDateValue);
            if (birthDate == null) {
                return false;
            }

            LocalDate referenceDate = LocalDate.now();
            if (context != null && context.containsKey("currentDate")) {
                referenceDate = parseDate(context.get("currentDate"));
            }

            long years = ChronoUnit.YEARS.between(birthDate, referenceDate);
            return years <= ((Number) maxAgeValue).longValue();

        }
        catch (Exception e) {
            log.error("Error validating maximum age: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Validate minimum amount
     */
    private boolean validateMinimumAmount(Object amountValue, Object minAmountValue) {
        try {
            if (!(amountValue instanceof Number) || !(minAmountValue instanceof Number)) {
                return false;
            }

            double amount = ((Number) amountValue).doubleValue();
            double minAmount = ((Number) minAmountValue).doubleValue();

            return amount >= minAmount;

        }
        catch (Exception e) {
            log.error("Error validating minimum amount: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Validate format (basic implementation)
     */
    private boolean validateFormat(Object value, Object formatValue) {
        if (value == null || formatValue == null) {
            return false;
        }

        String stringValue = value.toString();
        String format = formatValue.toString();

        switch (format.toLowerCase()) {
            case "email":
                return stringValue.contains("@") && stringValue.contains(".");
            case "phone":
                return stringValue.matches("\\+?[0-9\\s\\-()]+");
            case "passport":
                return stringValue.matches("^[A-Z0-9]+$") && stringValue.length() >= 6;
            default:
                return true; // Unknown format, assume valid
        }
    }

    /**
     * Validate date range
     */
    private boolean validateDateRange(Object dateValue, Object rangeValue, Map<String, Object> context) {
        try {
            LocalDate date = parseDate(dateValue);
            if (date == null) {
                return false;
            }

            if (rangeValue instanceof Map) {
                Map<?, ?> range = (Map<?, ?>) rangeValue;
                LocalDate startDate = parseDate(range.get("start"));
                LocalDate endDate = parseDate(range.get("end"));

                if (startDate != null && date.isBefore(startDate)) {
                    return false;
                }
                if (endDate != null && date.isAfter(endDate)) {
                    return false;
                }

                return true;
            }

            return false;

        }
        catch (Exception e) {
            log.error("Error validating date range: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Parse date from various formats
     */
    private LocalDate parseDate(Object dateValue) {
        if (dateValue == null) {
            return null;
        }

        if (dateValue instanceof LocalDate) {
            return (LocalDate) dateValue;
        }

        if (dateValue instanceof String) {
            try {
                return LocalDate.parse((String) dateValue);
            }
            catch (DateTimeParseException e) {
                log.warn("Failed to parse date string: {}", dateValue);
                return null;
            }
        }

        return null;
    }

}