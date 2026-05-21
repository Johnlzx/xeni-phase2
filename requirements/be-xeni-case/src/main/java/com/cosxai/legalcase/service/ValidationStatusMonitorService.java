package com.cosxai.legalcase.service;

/**
 * Service for monitoring validation status changes and triggering summary generation when
 * all critical legal rule results are resolved
 */
public interface ValidationStatusMonitorService {

    /**
     * Check if all critical validation issues are resolved for a profile
     * @param profileId Profile ID to check
     * @return true if all critical issues are resolved, false otherwise
     */
    boolean areAllCriticalIssuesResolved(String profileId);

    /**
     * Validation status summary
     */
    record ValidationStatusSummary(String profileId, int totalValidations, int criticalIssues,
            int unresolvedCriticalIssues, int resolvedCriticalIssues, boolean allCriticalIssuesResolved,
            boolean readyForSummary, java.time.LocalDateTime lastChecked) {
    }

}