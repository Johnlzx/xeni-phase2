package com.cosxai.legalcase.service;

import com.cosxai.legalcase.dto.ProfileConsolidationRequest;
import com.cosxai.legalcase.dto.ProfileConsolidationResult;

/**
 * Service interface for profile consolidation utilities Profile consolidation is now
 * handled by ProfileConsolidationNode in the processing workflow This interface provides
 * helper methods for consolidation operations
 */
public interface ProfileConsolidationService {

    /**
     * Get consolidation preview without saving changes Shows what would change if
     * consolidation is executed
     * @param request Consolidation request with preview mode
     * @return Preview of consolidation results without applying changes
     */
    ProfileConsolidationResult previewConsolidation(ProfileConsolidationRequest request);

    /**
     * Validate consolidation request parameters
     * @param request Consolidation request to validate
     * @return Validation result with any issues found
     */
    ProfileConsolidationResult validateConsolidationRequest(ProfileConsolidationRequest request);

}