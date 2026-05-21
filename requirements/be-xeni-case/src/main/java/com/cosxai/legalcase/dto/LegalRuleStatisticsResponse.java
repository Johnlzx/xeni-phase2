package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Response DTO for legal rule statistics
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Statistics about legal rules")
public class LegalRuleStatisticsResponse {

    @Schema(description = "Total number of legal rules", example = "150")
    private Long total;

    @Schema(description = "Number of active legal rules", example = "142")
    private Long active;

    @Schema(description = "Number of inactive legal rules", example = "8")
    private Long inactive;

    @Schema(description = "Number of critical severity rules", example = "45")
    private Long critical;

    @Schema(description = "Number of high severity rules", example = "38")
    private Long high;

    @Schema(description = "Number of medium severity rules", example = "42")
    private Long medium;

    @Schema(description = "Number of low severity rules", example = "20")
    private Long low;

    @Schema(description = "Number of info severity rules", example = "5")
    private Long info;

    @Schema(description = "Number of unique countries covered", example = "25")
    private Integer countries;

    @Schema(description = "Number of unique visa types covered", example = "8")
    private Integer visaTypes;

    @Schema(description = "Count of rules by category")
    private Map<String, Long> rulesByCategory;

    @Schema(description = "Count of rules by severity")
    private Map<String, Long> rulesBySeverity;

    @Schema(description = "Most frequently used tags")
    private Map<String, Long> topTags;

    @Schema(description = "Number of rules expiring within 30 days", example = "3")
    private Long expiringWithin30Days;

    @Schema(description = "Number of rules without expiration date", example = "120")
    private Long withoutExpirationDate;

    @Schema(description = "Average priority weight", example = "150.5")
    private Double averagePriorityWeight;

    @Schema(description = "Highest priority weight", example = "1000")
    private Integer maxPriorityWeight;

    @Schema(description = "Lowest priority weight", example = "10")
    private Integer minPriorityWeight;

}