package com.cosxai.legalcase.enums;

/**
 * Enum for data confidence levels
 */
public enum ConfidenceLevel {

    /**
     * Very high confidence (90-100%)
     */
    VERY_HIGH(0.90, 1.00, "Very High - Clear and unambiguous data"),

    /**
     * High confidence (75-90%)
     */
    HIGH(0.75, 0.90, "High - Clear data with minor ambiguity"),

    /**
     * Medium confidence (50-75%)
     */
    MEDIUM(0.50, 0.75, "Medium - Some uncertainty or format issues"),

    /**
     * Low confidence (25-50%)
     */
    LOW(0.25, 0.50, "Low - Significant uncertainty or quality issues"),

    /**
     * Very low confidence (0-25%)
     */
    VERY_LOW(0.00, 0.25, "Very Low - Highly uncertain or poor quality data"),

    /**
     * Unknown confidence level
     */
    UNKNOWN(0.00, 0.00, "Unknown - Confidence level not determined");

    private final double minScore;

    private final double maxScore;

    private final String description;

    ConfidenceLevel(double minScore, double maxScore, String description) {
        this.minScore = minScore;
        this.maxScore = maxScore;
        this.description = description;
    }

    public double getMinScore() {
        return minScore;
    }

    public double getMaxScore() {
        return maxScore;
    }

    public String getDescription() {
        return description;
    }

    /**
     * Determine confidence level based on numerical score
     */
    public static ConfidenceLevel fromScore(double score) {
        if (score >= 0.90)
            return VERY_HIGH;
        if (score >= 0.75)
            return HIGH;
        if (score >= 0.50)
            return MEDIUM;
        if (score >= 0.25)
            return LOW;
        if (score > 0.00)
            return VERY_LOW;
        return UNKNOWN;
    }

    /**
     * Check if this is an acceptable confidence level
     */
    public boolean isAcceptable() {
        return this == VERY_HIGH || this == HIGH || this == MEDIUM;
    }

    /**
     * Check if this level requires manual verification
     */
    public boolean requiresVerification() {
        return this == LOW || this == VERY_LOW || this == UNKNOWN;
    }

    /**
     * Get the median score
     */
    public double getMidScore() {
        return (minScore + maxScore) / 2.0;
    }

}