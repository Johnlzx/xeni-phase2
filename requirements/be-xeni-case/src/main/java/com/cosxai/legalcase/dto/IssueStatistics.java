package com.cosxai.legalcase.dto;

import com.cosxai.legalcase.enums.IssueStatus;
import com.cosxai.legalcase.enums.ValidationSeverity;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Unified statistics for validation issues Provides comprehensive metrics and computed
 * properties
 */
@Data
@Builder
public class IssueStatistics {

    /**
     * Total number of issues
     */
    private Integer total;

    /**
     * Number of critical issues
     */
    private Integer critical;

    /**
     * Number of resolved issues
     */
    private Integer resolved;

    /**
     * Number of ignored issues
     */
    private Integer ignored;

    /**
     * Number of pending issues
     */
    private Integer pending;

    /**
     * Number of acknowledged issues
     */
    private Integer acknowledged;

    /**
     * Number of deactivated issues
     */
    private Integer deactivated;

    /**
     * Get number of unresolved issues (pending + acknowledged)
     */
    public Integer getUnresolved() {
        return total - resolved - ignored - deactivated;
    }

    /**
     * Check if there are unresolved critical issues
     */
    public Boolean hasUnresolvedCritical() {
        return critical > 0 && getUnresolved() > 0;
    }

    /**
     * Get completion percentage (resolved + ignored / total)
     */
    public Integer getCompletionPercentage() {
        if (total == 0)
            return 100;
        return Math.round(((float) (resolved + ignored + deactivated) / total) * 100);
    }

    /**
     * Check if all issues are handled (resolved or ignored)
     */
    public Boolean isFullyHandled() {
        return getUnresolved() == 0;
    }

    /**
     * Factory method to create statistics from a list of issues
     */
    public static IssueStatistics fromIssues(List<? extends HasIssueProperties> issues) {
        if (issues == null || issues.isEmpty()) {
            return IssueStatistics.builder()
                .total(0)
                .critical(0)
                .resolved(0)
                .ignored(0)
                .pending(0)
                .acknowledged(0)
                .deactivated(0)
                .build();
        }

        int total = issues.size();
        int critical = (int) issues.stream()
            .filter(issue -> issue.getSeverity() == ValidationSeverity.CRITICAL)
            .count();
        int resolved = (int) issues.stream().filter(issue -> issue.getStatus() == IssueStatus.RESOLVED).count();
        int ignored = (int) issues.stream().filter(issue -> issue.getStatus() == IssueStatus.IGNORED).count();
        int acknowledged = (int) issues.stream().filter(issue -> issue.getStatus() == IssueStatus.ACKNOWLEDGED).count();
        int deactivated = (int) issues.stream().filter(issue -> issue.getStatus() == IssueStatus.DEACTIVATED).count();
        int pending = total - resolved - ignored - acknowledged - deactivated;

        return IssueStatistics.builder()
            .total(total)
            .critical(critical)
            .resolved(resolved)
            .ignored(ignored)
            .pending(pending)
            .acknowledged(acknowledged)
            .deactivated(deactivated)
            .build();
    }

    /**
     * Interface for objects that have issue properties
     */
    public interface HasIssueProperties {

        ValidationSeverity getSeverity();

        IssueStatus getStatus();

    }

}
