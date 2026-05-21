package com.cosxai.legalcase.service.grouping;

import com.cosxai.legalcase.domain.DocumentType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry for grouping rules. Maps document types to their specific grouping rules.
 * Falls back to DefaultGroupingRule for types without specific rules.
 */
@Slf4j
@Component
public class GroupingRuleRegistry {

    private final Map<DocumentType, GroupingRule> rulesByType = new HashMap<>();

    private final DefaultGroupingRule defaultRule;

    public GroupingRuleRegistry(List<GroupingRule> rules, DefaultGroupingRule defaultRule) {
        this.defaultRule = defaultRule;

        // Register rules by their applicable types
        for (GroupingRule rule : rules) {
            if (rule instanceof DefaultGroupingRule) {
                continue; // Skip default rule in type mapping
            }
            for (DocumentType type : rule.getApplicableTypes()) {
                rulesByType.put(type, rule);
                log.debug("Registered {} for document type {}", rule.getClass().getSimpleName(), type);
            }
        }

        log.info("Initialized GroupingRuleRegistry with {} type-specific rules", rulesByType.size());
    }

    /**
     * Get the grouping rule for a document type. Returns the specific rule if registered,
     * otherwise the default rule.
     */
    public GroupingRule getRuleForType(DocumentType documentType) {
        if (documentType == null) {
            return defaultRule;
        }
        return rulesByType.getOrDefault(documentType, defaultRule);
    }

    /**
     * Check if a document type has a specific (non-default) grouping rule.
     */
    public boolean hasSpecificRule(DocumentType documentType) {
        return documentType != null && rulesByType.containsKey(documentType);
    }

}
