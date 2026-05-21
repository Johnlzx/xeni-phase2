package com.cosxai.legalcase.util.expression;

/**
 * Defines when an expression handler should be executed during the data processing
 * pipeline.
 *
 * <p>
 * The expression evaluation occurs in two distinct phases:
 * <ol>
 * <li><b>DUMMY_DATA</b>: During schema initialization, when generating default dummy
 * data. Used for template substitution to fill in placeholder values with meaningful
 * defaults.</li>
 * <li><b>DATA_MERGE</b>: After merging real data with dummy data, when computing derived
 * fields. Used for expressions that calculate values based on actual data presence.</li>
 * </ol>
 *
 * <p>
 * Expression type to phase mapping:
 * <ul>
 * <li>{@code substituteTemplate()} → DUMMY_DATA (replaces {{sponsorFullName}} with
 * default name)</li>
 * <li>{@code exists()}, {@code len()} → DATA_MERGE (calculates based on actual data)</li>
 * <li>{@code calculateDuration()}, {@code mapVisitCount()} → DATA_MERGE</li>
 * </ul>
 */
public enum EvaluationPhase {

    /**
     * Execute during dummy data generation (schema initialization). Used for template
     * substitution that needs default values.
     */
    DUMMY_DATA,

    /**
     * Execute after merging real data with dummy data. Used for computing derived fields
     * based on actual data presence.
     */
    DATA_MERGE,

    /**
     * Execute in both phases. Use sparingly - most expressions should have a specific
     * phase.
     */
    BOTH

}