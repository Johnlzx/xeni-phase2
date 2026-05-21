package com.cosxai.legalcase.enums;

/**
 * Defines how a legal rule should be validated
 */
public enum ValidationExecutionType {

    /**
     * Rule is validated using code-based logic Examples: Document relevance check, format
     * validation, required field presence
     */
    CODE_BASED,

    /**
     * Rule is validated using LLM-based analysis Examples: Content analysis, semantic
     * validation, complex business rules
     */
    LLM_BASED,

    /**
     * Rule can be validated using either approach Default value for backward
     * compatibility
     */
    HYBRID

}