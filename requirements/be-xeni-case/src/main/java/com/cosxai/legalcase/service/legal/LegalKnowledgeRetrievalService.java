package com.cosxai.legalcase.service.legal;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.LegalRule;
import com.cosxai.legalcase.domain.Profile;
import com.cosxai.legalcase.enums.LegalRuleCategory;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.enums.VisaType;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Legal knowledge retrieval service for RAG-based legal validation Implements hybrid
 * search combining semantic similarity and structured filtering
 */
public interface LegalKnowledgeRetrievalService {

    /**
     * Retrieve relevant legal rules for a profile validation
     */
    RetrievalResult retrieveRelevantRules(Profile profile, LegalCase legalCase, int limit);

    /**
     * Semantic search for legal rules based on query text
     */
    RetrievalResult semanticSearch(String query, VisaType visaType, String countryCode, BigDecimal confidenceThreshold,
            int limit);

    /**
     * Hybrid search combining semantic search with structured filtering
     */
    RetrievalResult hybridSearch(String query, VisaType visaType, String countryCode, LegalRuleCategory category,
            ValidationSeverity minSeverity, BigDecimal confidenceThreshold, int limit);

    /**
     * Get contextual rules based on profile data and case context
     */
    RetrievalResult getContextualRules(Profile profile, LegalCase legalCase, List<String> focusFieldPaths, int limit);

    /**
     * Retrieve critical rules that must be validated
     */
    RetrievalResult getCriticalRules(VisaType visaType, String countryCode, int limit);

    /**
     * Retrieve rules for specific field validation
     */
    RetrievalResult getFieldSpecificRules(String fieldPath, VisaType visaType, String countryCode, int limit);

    /**
     * Retrieve rules by category with contextual filtering
     */
    RetrievalResult getRulesByCategory(LegalRuleCategory category, VisaType visaType, String countryCode, int limit);

    /**
     * Get recommendations based on profile analysis
     */
    RetrievalResult getRecommendationRules(Profile profile, LegalCase legalCase, int limit);

    /**
     * Retrieval result container
     */
    @Data
    class RetrievalResult {

        private List<LegalRule> rules;

        private List<BigDecimal> relevanceScores;

        private Map<String, Object> retrievalMetadata;

        private String retrievalMethod;

        private int totalFound;

        private long retrievalTimeMs;

        public RetrievalResult(List<LegalRule> rules, List<BigDecimal> relevanceScores, String retrievalMethod) {
            this.rules = rules;
            this.relevanceScores = relevanceScores;
            this.retrievalMethod = retrievalMethod;
            this.totalFound = rules != null ? rules.size() : 0;
        }

        /**
         * Check if retrieval was successful
         */
        public boolean isSuccessful() {
            return rules != null && !rules.isEmpty();
        }

        /**
         * Get the highest relevance score
         */
        public BigDecimal getHighestRelevanceScore() {
            if (relevanceScores == null || relevanceScores.isEmpty()) {
                return BigDecimal.ZERO;
            }
            return relevanceScores.stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        }

        /**
         * Get the average relevance score
         */
        public BigDecimal getAverageRelevanceScore() {
            if (relevanceScores == null || relevanceScores.isEmpty()) {
                return BigDecimal.ZERO;
            }
            BigDecimal sum = relevanceScores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            return sum.divide(BigDecimal.valueOf(relevanceScores.size()), 4, java.math.RoundingMode.HALF_UP);
        }

        /**
         * Filter rules by minimum relevance score
         */
        public void filterByMinRelevance(BigDecimal minScore) {
            if (rules == null || relevanceScores == null || rules.size() != relevanceScores.size()) {
                return;
            }

            List<LegalRule> filteredRules = new java.util.ArrayList<>();
            List<BigDecimal> filteredScores = new java.util.ArrayList<>();

            for (int i = 0; i < rules.size(); i++) {
                if (relevanceScores.get(i).compareTo(minScore) >= 0) {
                    filteredRules.add(rules.get(i));
                    filteredScores.add(relevanceScores.get(i));
                }
            }

            this.rules = filteredRules;
            this.relevanceScores = filteredScores;
            this.totalFound = filteredRules.size();
        }

    }

}