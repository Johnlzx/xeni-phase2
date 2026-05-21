package com.cosxai.legalcase.service.impl;

import com.cosxai.legalcase.domain.LegalValidationResult;
import com.cosxai.legalcase.enums.ValidationSeverity;
import com.cosxai.legalcase.repository.LegalValidationResultRepository;
import com.cosxai.legalcase.repository.ProfileRepository;
import com.cosxai.legalcase.service.ProfileService;
import com.cosxai.legalcase.service.ValidationStatusMonitorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Implementation of ValidationStatusMonitorService Monitors critical validation issues
 * and triggers summary generation when resolved
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ValidationStatusMonitorServiceImpl implements ValidationStatusMonitorService {

    private final LegalValidationResultRepository validationResultRepository;

    private final ProfileRepository profileRepository;

    private final ProfileService profileService;

    @Override
    public boolean areAllCriticalIssuesResolved(String profileId) {
        log.debug("Checking if all critical issues are resolved for profile: {}", profileId);

        try {
            // Get all current validation results for the profile
            List<LegalValidationResult> allResults = validationResultRepository.findAll()
                .stream()
                .filter(r -> profileId.equals(r.getProfile().getId()))
                .filter(r -> Boolean.TRUE.equals(r.getIsCurrent()))
                .toList();

            // Filter for critical issues
            List<LegalValidationResult> criticalResults = allResults.stream()
                .filter(r -> r.getSeverity() == ValidationSeverity.CRITICAL)
                .toList();

            if (criticalResults.isEmpty()) {
                log.debug("No critical validation issues found for profile: {}", profileId);
                return true;
            }

            // Check if all critical issues are resolved
            long unresolvedCriticalCount = criticalResults.stream()
                .filter(r -> !Boolean.TRUE.equals(r.getIsResolved()))
                .count();

            boolean allResolved = unresolvedCriticalCount == 0;

            log.info("Critical issues status for profile {}: {} total critical, {} unresolved, all resolved: {}",
                    profileId, criticalResults.size(), unresolvedCriticalCount, allResolved);

            return allResolved;

        }
        catch (Exception e) {
            log.error("Error checking critical issues for profile: {}", profileId, e);
            return false;
        }
    }

}