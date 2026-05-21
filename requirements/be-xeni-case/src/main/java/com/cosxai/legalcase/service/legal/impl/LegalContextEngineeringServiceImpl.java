package com.cosxai.legalcase.service.legal.impl;

import com.cosxai.legalcase.domain.LegalRule;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.service.legal.LegalContextEngineeringService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Implementation of LegalContextEngineeringService Implements the four context
 * engineering strategies from LangChain: Write Context, Select Context, Compress Context,
 * Isolate Context
 */
@Service
@Slf4j
public class LegalContextEngineeringServiceImpl implements LegalContextEngineeringService {

    // Estimated tokens per word (approximation)
    private static final double TOKENS_PER_WORD = 1.3;

    @Override
    public StructuredContext writeContext(List<LegalRule> rules, Profile profile) {
        log.debug("Writing structured context for {} rules", rules.size());

        StructuredContext context = new StructuredContext();

        // Group rules by category
        Map<LegalRuleCategory, List<LegalRule>> rulesByCategory = rules.stream()
            .filter(rule -> rule.getCategory() != null)
            .collect(Collectors.groupingBy(LegalRule::getCategory));

        context.setRulesByCategory(rulesByCategory);

        // Extract key requirements
        List<String> keyRequirements = extractKeyRequirements(rules);
        context.setKeyRequirements(keyRequirements);

        // Extract critical warnings
        List<String> criticalWarnings = extractCriticalWarnings(rules);
        context.setCriticalWarnings(criticalWarnings);

        // Build structured text
        String structuredText = buildStructuredText(rulesByCategory, keyRequirements);
        context.setStructuredText(structuredText);

        // Estimate token count
        int estimatedTokens = estimateTokenCount(structuredText);
        context.setEstimatedTokens(estimatedTokens);

        // Add metadata
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("totalRules", rules.size());
        metadata.put("categoriesCount", rulesByCategory.size());
        metadata.put("profileId", profile.getId());
        metadata.put("generatedAt", new Date());
        context.setContextMetadata(metadata);

        log.debug("Structured context created with {} tokens", estimatedTokens);
        return context;
    }

    @Override
    public ContextSelectionResult selectContext(List<LegalRule> rules, ValidationScope scope) {
        log.debug("Selecting context for scope: {}", scope.getValidationType());

        ContextSelectionResult result = new ContextSelectionResult();
        List<LegalRule> selectedRules = new ArrayList<>();
        Map<String, Double> selectionScores = new HashMap<>();
        List<LegalRule> excludedRules = new ArrayList<>();

        for (LegalRule rule : rules) {
            double score = calculateSelectionScore(rule, scope);
            String ruleId = rule.getId();

            selectionScores.put(ruleId, score);

            // Selection criteria based on scope
            boolean shouldSelect = shouldSelectRule(rule, scope, score);

            if (shouldSelect) {
                selectedRules.add(rule);
            }
            else {
                excludedRules.add(rule);
            }
        }

        result.setSelectedRules(selectedRules);
        result.setSelectionScores(selectionScores);
        result.setExcludedRules(excludedRules);
        result.setSelectionRationale(buildSelectionRationale(scope, selectedRules.size(), excludedRules.size()));

        // Add metadata
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("selectionStrategy", scope.getValidationType());
        metadata.put("totalRulesEvaluated", rules.size());
        metadata.put("averageScore",
                selectionScores.values().stream().mapToDouble(Double::doubleValue).average().orElse(0.0));
        result.setSelectionMetadata(metadata);

        log.debug("Selected {} rules, excluded {} rules", selectedRules.size(), excludedRules.size());
        return result;
    }

    @Override
    public CompressedContext compressContext(StructuredContext context, int maxTokens,
            List<String> preserveCategories) {
        log.debug("Compressing context from {} tokens to max {} tokens", context.getEstimatedTokens(), maxTokens);

        CompressedContext result = new CompressedContext();
        result.setOriginalTokens(context.getEstimatedTokens());

        if (context.getEstimatedTokens() <= maxTokens) {
            // No compression needed
            result.setCompressedText(context.getStructuredText());
            result.setCompressedTokens(context.getEstimatedTokens());
            result.setCompressionRatio(1.0);
            result.setPreservedElements(List.of("All content preserved"));
            result.setRemovedElements(Collections.emptyList());
        }
        else {
            // Perform compression
            CompressedContext compressed = performCompression(context, maxTokens, preserveCategories);
            result = compressed;
        }

        // Add compression metadata
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("compressionTarget", maxTokens);
        metadata.put("preserveCategories", preserveCategories);
        metadata.put("compressionSuccessful", result.isCompressionSuccessful());
        result.setCompressionMetadata(metadata);

        log.debug("Compression completed: {}", result.getCompressionStats());
        return result;
    }

    @Override
    public IsolatedContext isolateContext(List<LegalRule> rules, String fieldPath, String validationType) {
        log.debug("Isolating context for field: {} with validation type: {}", fieldPath, validationType);

        IsolatedContext result = new IsolatedContext();
        result.setFieldPath(fieldPath);
        result.setValidationType(validationType);

        // Filter rules relevant to the field or validation type
        List<LegalRule> relevantRules = filterRelevantRules(rules, fieldPath, validationType);
        result.setRelevantRules(relevantRules);

        // Create focused context
        String focusedContext = createFocusedContext(relevantRules, fieldPath, validationType);
        result.setFocusedContext(focusedContext);

        // Generate validation instructions
        List<String> instructions = generateValidationInstructions(fieldPath, validationType, relevantRules);
        result.setValidationInstructions(instructions);

        // Add field-specific metadata
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("totalRules", rules.size());
        metadata.put("relevantRules", relevantRules.size());
        metadata.put("isolationStrategy", validationType);
        metadata.put("fieldPath", fieldPath);
        result.setFieldSpecificMetadata(metadata);

        log.debug("Isolated context created with {} relevant rules for field: {}", relevantRules.size(), fieldPath);
        return result;
    }

    @Override
    public EngineeringResult engineerContext(List<LegalRule> rules, Profile profile, ValidationScope scope,
            ContextConfig config) {
        log.debug("Engineering complete context for {} rules with config: {}", rules.size(), config.getOutputFormat());

        long startTime = System.currentTimeMillis();
        EngineeringResult result = new EngineeringResult();

        try {
            // Step 1: Write Context
            StructuredContext structuredContext = writeContext(rules, profile);
            result.setStructuredContext(structuredContext);

            // Step 2: Select Context
            ContextSelectionResult selectionResult = selectContext(rules, scope);
            result.setSelectionResult(selectionResult);

            // Step 3: Compress Context
            List<String> preserveCategories = config.getPriorityCategories() != null ? config.getPriorityCategories()
                    : Arrays.asList("CRITICAL", "WARNING");
            CompressedContext compressedContext = compressContext(structuredContext, config.getMaxTokens(),
                    preserveCategories);
            result.setCompressedContext(compressedContext);

            // Step 4: Isolate Context (if field-specific scope)
            if (scope.getFieldPaths() != null && !scope.getFieldPaths().isEmpty()) {
                String primaryField = scope.getFieldPaths().get(0);
                IsolatedContext isolatedContext = isolateContext(selectionResult.getSelectedRules(), primaryField,
                        scope.getValidationType());
                result.setIsolatedContext(isolatedContext);
            }

            // Determine final context based on configuration
            String finalContext = result.getBestContext(config);
            result.setFinalContext(finalContext);

            // Calculate processing time
            long processingTime = System.currentTimeMillis() - startTime;
            result.setProcessingTimeMs(processingTime);

            // Add engineering metadata
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("inputRulesCount", rules.size());
            metadata.put("profileId", profile.getId());
            metadata.put("validationScope", scope.getValidationType());
            metadata.put("outputFormat", config.getOutputFormat());
            metadata.put("processingTimeMs", processingTime);
            result.setEngineeringMetadata(metadata);

        }
        catch (Exception e) {
            log.error("Error during context engineering: {}", e.getMessage(), e);
            // Return minimal fallback result
            result = createFallbackResult(rules, profile, scope, startTime);
        }

        log.debug("Context engineering completed in {}ms", result.getProcessingTimeMs());
        return result;
    }

    // Private helper methods

    private List<String> extractKeyRequirements(List<LegalRule> rules) {
        return rules.stream()
            .filter(rule -> rule.getSeverity() == ValidationSeverity.CRITICAL
                    || rule.getSeverity() == ValidationSeverity.WARNING)
            .map(rule -> rule.getRuleTitle() + ": " + rule.getRuleDescription())
            .limit(10) // Limit to top 10 key requirements
            .collect(Collectors.toList());
    }

    private List<String> extractCriticalWarnings(List<LegalRule> rules) {
        return rules.stream()
            .filter(rule -> rule.getSeverity() == ValidationSeverity.CRITICAL)
            .map(rule -> "CRITICAL: " + rule.getRuleTitle())
            .collect(Collectors.toList());
    }

    private String buildStructuredText(Map<LegalRuleCategory, List<LegalRule>> rulesByCategory,
            List<String> keyRequirements) {
        StringBuilder sb = new StringBuilder();

        sb.append("LEGAL REQUIREMENTS SUMMARY\n");
        sb.append("=========================\n\n");

        // Add key requirements first
        if (!keyRequirements.isEmpty()) {
            sb.append("KEY REQUIREMENTS:\n");
            keyRequirements.forEach(req -> sb.append("• ").append(req).append("\n"));
            sb.append("\n");
        }

        // Add rules by category
        sb.append("DETAILED RULES BY CATEGORY:\n");
        for (Map.Entry<LegalRuleCategory, List<LegalRule>> entry : rulesByCategory.entrySet()) {
            sb.append("\n").append(entry.getKey()).append(":\n");
            sb.append("-".repeat(entry.getKey().toString().length() + 1)).append("\n");

            for (LegalRule rule : entry.getValue()) {
                sb.append("• ").append(rule.getRuleTitle()).append("\n");
                sb.append("  ").append(rule.getRuleDescription()).append("\n");
                if (rule.getSeverity() != null) {
                    sb.append("  Severity: ").append(rule.getSeverity()).append("\n");
                }
                sb.append("\n");
            }
        }

        return sb.toString();
    }

    private int estimateTokenCount(String text) {
        if (text == null || text.trim().isEmpty()) {
            return 0;
        }

        String[] words = text.split("\\s+");
        return (int) Math.ceil(words.length * TOKENS_PER_WORD);
    }

    private double calculateSelectionScore(LegalRule rule, ValidationScope scope) {
        double score = 0.5; // Base score

        // Boost for severity
        if (rule.getSeverity() == ValidationSeverity.CRITICAL) {
            score += 0.3;
        }
        else if (rule.getSeverity() == ValidationSeverity.WARNING) {
            score += 0.2;
        }

        // Boost for category match
        if (scope.getCategories() != null && scope.getCategories().contains(rule.getCategory())) {
            score += 0.2;
        }

        // Boost for field path relevance
        if (scope.getFieldPaths() != null && !scope.getFieldPaths().isEmpty()) {
            Map<String, Object> validationCondition = rule.getValidationCondition();
            if (validationCondition != null) {
                for (String fieldPath : scope.getFieldPaths()) {
                    // Check if field path is mentioned in validation condition
                    String fieldPathInCondition = (String) validationCondition.get("field_path");
                    if (fieldPathInCondition != null && fieldPathInCondition.contains(fieldPath)) {
                        score += 0.2;
                        break;
                    }
                }
            }
        }

        // Critical only filter
        if (scope.isCriticalOnly() && rule.getSeverity() != ValidationSeverity.CRITICAL) {
            score *= 0.3; // Significantly reduce score for non-critical rules
        }

        return Math.min(1.0, Math.max(0.0, score)); // Clamp between 0 and 1
    }

    private boolean shouldSelectRule(LegalRule rule, ValidationScope scope, double score) {
        // Always include critical rules unless score is very low
        if (rule.getSeverity() == ValidationSeverity.CRITICAL && score > 0.3) {
            return true;
        }

        // For critical-only scope, only include critical rules
        if (scope.isCriticalOnly()) {
            return rule.getSeverity() == ValidationSeverity.CRITICAL;
        }

        // General selection threshold
        return score >= 0.5;
    }

    private String buildSelectionRationale(ValidationScope scope, int selectedCount, int excludedCount) {
        return String.format(
                "Applied %s selection strategy. Selected %d rules based on relevance scores and validation scope criteria.",
                scope.getValidationType(), selectedCount);
    }

    private CompressedContext performCompression(StructuredContext context, int maxTokens,
            List<String> preserveCategories) {
        CompressedContext result = new CompressedContext();

        // Simple compression strategy: prioritize content
        StringBuilder compressed = new StringBuilder();
        List<String> preserved = new ArrayList<>();
        List<String> removed = new ArrayList<>();

        // Always preserve critical warnings
        if (context.getCriticalWarnings() != null && !context.getCriticalWarnings().isEmpty()) {
            compressed.append("CRITICAL WARNINGS:\n");
            context.getCriticalWarnings().forEach(warning -> {
                compressed.append("• ").append(warning).append("\n");
                preserved.add("Critical warning: " + warning);
            });
            compressed.append("\n");
        }

        // Preserve key requirements (compressed)
        if (context.getKeyRequirements() != null && !context.getKeyRequirements().isEmpty()) {
            compressed.append("KEY REQUIREMENTS:\n");
            int requirementsToInclude = Math.min(5, context.getKeyRequirements().size());
            for (int i = 0; i < requirementsToInclude; i++) {
                String req = context.getKeyRequirements().get(i);
                compressed.append("• ").append(req).append("\n");
                preserved.add("Key requirement: " + req);
            }

            // Mark remaining as removed
            for (int i = requirementsToInclude; i < context.getKeyRequirements().size(); i++) {
                removed.add("Key requirement: " + context.getKeyRequirements().get(i));
            }
            compressed.append("\n");
        }

        // Add summary of rules by category (compressed format)
        if (context.getRulesByCategory() != null) {
            compressed.append("RULES SUMMARY:\n");
            for (Map.Entry<LegalRuleCategory, List<LegalRule>> entry : context.getRulesByCategory().entrySet()) {
                if (preserveCategories.contains(entry.getKey().toString()) || entry.getValue().size() <= 3) {
                    // Include full details for priority categories or small categories
                    compressed.append(entry.getKey()).append(": ");
                    compressed.append(entry.getValue().size()).append(" rules\n");
                    for (LegalRule rule : entry.getValue()) {
                        compressed.append("  - ").append(rule.getRuleTitle()).append("\n");
                        preserved.add("Rule: " + rule.getRuleTitle());
                    }
                }
                else {
                    // Just summary for other categories
                    compressed.append(entry.getKey())
                        .append(": ")
                        .append(entry.getValue().size())
                        .append(" rules (summary)\n");
                    removed.add("Detailed rules for category: " + entry.getKey());
                }
            }
        }

        String compressedText = compressed.toString();
        int compressedTokens = estimateTokenCount(compressedText);
        double compressionRatio = (double) compressedTokens / context.getEstimatedTokens();

        result.setCompressedText(compressedText);
        result.setOriginalTokens(context.getEstimatedTokens());
        result.setCompressedTokens(compressedTokens);
        result.setCompressionRatio(compressionRatio);
        result.setPreservedElements(preserved);
        result.setRemovedElements(removed);

        return result;
    }

    private List<LegalRule> filterRelevantRules(List<LegalRule> rules, String fieldPath, String validationType) {
        return rules.stream()
            .filter(rule -> isRuleRelevantToField(rule, fieldPath, validationType))
            .collect(Collectors.toList());
    }

    private boolean isRuleRelevantToField(LegalRule rule, String fieldPath, String validationType) {
        // Check if rule mentions the field path
        if (fieldPath != null && rule.getValidationCondition() != null) {
            String fieldPathInCondition = (String) rule.getValidationCondition().get("field_path");
            if (fieldPathInCondition != null && fieldPathInCondition.contains(fieldPath)) {
                return true;
            }
        }

        // Always include critical rules
        if (rule.getSeverity() == ValidationSeverity.CRITICAL) {
            return true;
        }

        // Field-specific validation types
        if ("field_validation".equals(validationType)) {
            if (fieldPath == null || rule.getValidationCondition() == null) {
                return true;
            }
            String fieldPathInCondition = (String) rule.getValidationCondition().get("field_path");
            return fieldPathInCondition == null || fieldPathInCondition.contains(fieldPath);
        }

        return true; // Default: include all rules
    }

    private String createFocusedContext(List<LegalRule> relevantRules, String fieldPath, String validationType) {
        StringBuilder sb = new StringBuilder();

        sb.append("FOCUSED VALIDATION CONTEXT\n");
        sb.append("=========================\n\n");

        if (fieldPath != null) {
            sb.append("Target Field: ").append(fieldPath).append("\n");
        }
        sb.append("Validation Type: ").append(validationType).append("\n\n");

        sb.append("APPLICABLE RULES:\n");
        for (int i = 0; i < relevantRules.size(); i++) {
            LegalRule rule = relevantRules.get(i);
            sb.append((i + 1)).append(". ").append(rule.getRuleTitle()).append("\n");
            sb.append("   ").append(rule.getRuleDescription()).append("\n");
            if (rule.getSeverity() != null) {
                sb.append("   Severity: ").append(rule.getSeverity()).append("\n");
            }
            sb.append("\n");
        }

        return sb.toString();
    }

    private List<String> generateValidationInstructions(String fieldPath, String validationType,
            List<LegalRule> relevantRules) {
        List<String> instructions = new ArrayList<>();

        if ("field_validation".equals(validationType)) {
            instructions.add("Focus validation on the specific field: " + fieldPath);
            instructions.add("Check field value against all applicable rules");
            instructions.add("Provide detailed feedback for any violations");
        }
        else if ("profile".equals(validationType)) {
            instructions.add("Perform comprehensive profile validation");
            instructions.add("Check all profile fields against legal requirements");
        }
        else {
            instructions.add("Validate according to " + validationType + " requirements");
        }

        // Add rule-specific instructions
        long criticalRulesCount = relevantRules.stream()
            .filter(rule -> rule.getSeverity() == ValidationSeverity.CRITICAL)
            .count();

        if (criticalRulesCount > 0) {
            instructions.add("Pay special attention to " + criticalRulesCount + " critical rules");
        }

        instructions.add("Provide confidence scores for each validation result");
        instructions.add("Include specific recommendations for any issues found");

        return instructions;
    }

    private EngineeringResult createFallbackResult(List<LegalRule> rules, Profile profile, ValidationScope scope,
            long startTime) {
        EngineeringResult fallback = new EngineeringResult();

        // Create minimal structured context
        StructuredContext structuredContext = new StructuredContext();
        structuredContext.setStructuredText("Legal validation rules applicable to the profile.");
        structuredContext.setEstimatedTokens(100);
        fallback.setStructuredContext(structuredContext);

        // Simple context selection
        ContextSelectionResult selectionResult = new ContextSelectionResult();
        selectionResult.setSelectedRules(rules);
        selectionResult.setSelectionRationale("Fallback: all rules selected");
        fallback.setSelectionResult(selectionResult);

        // Set final context
        fallback.setFinalContext("Basic legal validation context with " + rules.size() + " rules.");

        // Set processing time
        fallback.setProcessingTimeMs(System.currentTimeMillis() - startTime);

        return fallback;
    }

}