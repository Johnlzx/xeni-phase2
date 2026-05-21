package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.LegalCase;
import com.cosxai.legalcase.domain.CaseDocumentationStatus;
import com.cosxai.legalcase.enums.CaseMemberRole;
import com.cosxai.legalcase.repository.LegalCaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Row-Level Security service for Legal Cases Enforces data access control based on user
 * roles and case assignments
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CaseRlsService {

    private final SecurityContextService securityContext;

    private final LegalCaseRepository legalCaseRepository;

    /**
     * Check if current user can access a specific case
     * @param caseId Case ID to check
     * @return true if user has access, false otherwise
     */
    public boolean canAccessCase(String caseId) {
        String memberId = securityContext.requireMemberId();
        CaseMemberRole role = securityContext.requireRole();

        log.debug("Checking access for member {} with role {} to case {}", memberId, role, caseId);

        // Admin has global access
        if (role == CaseMemberRole.ADMIN) {
            log.debug("Admin role detected - granting global access");
            return true;
        }

        // For Advisor and Assistant, check assignment
        Optional<LegalCase> caseOpt = legalCaseRepository.findById(caseId);
        if (caseOpt.isEmpty()) {
            log.debug("Case {} not found", caseId);
            return false;
        }

        LegalCase legalCase = caseOpt.get();
        boolean hasAccess = isAssignedToCase(legalCase, memberId, role);

        log.debug("Access check result for case {}: {}", caseId, hasAccess);
        return hasAccess;
    }

    /**
     * Validate advisor assignment for case operations ADVISOR can only assign themselves
     * as advisor (create or update) ADMIN can assign any advisor
     * @param newAdvisorId The advisor ID to be assigned
     * @param currentAdvisorId Current advisor ID (for updates, null for creates)
     * @return true if assignment is valid, false otherwise
     */
    public boolean canAssignAdvisor(String newAdvisorId, String currentAdvisorId) {
        CaseMemberRole role = securityContext.requireRole();
        String currentMemberId = securityContext.requireMemberId();

        // Admin can assign any advisor
        if (role == CaseMemberRole.ADMIN) {
            return true;
        }

        // Advisor can only assign themselves or keep current assignment
        if (role == CaseMemberRole.ADVISOR) {
            // If newAdvisorId is null, it means no change
            if (newAdvisorId == null) {
                return true;
            }

            // For updates: can keep current advisor or assign self
            if (currentAdvisorId != null) {
                return newAdvisorId.equals(currentAdvisorId) || newAdvisorId.equals(currentMemberId);
            }

            // For creates: can only assign self
            return newAdvisorId.equals(currentMemberId);
        }

        // Assistant cannot assign advisors
        return false;
    }

    /**
     * Get specification for filtering cases based on current user's role and assignments
     * @return JPA Specification for case filtering
     */
    public Specification<LegalCase> getCaseAccessSpecification() {
        String memberId = securityContext.requireMemberId();
        CaseMemberRole role = securityContext.requireRole();
        String workspaceId = securityContext.requireWorkspaceId();

        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Always filter by workspace
            predicates.add(criteriaBuilder.equal(root.get("workspaceId"), workspaceId));

            // Apply role-based filtering
            if (role == CaseMemberRole.ADMIN) {
                // Admin sees all cases in workspace (no additional filter)
                log.debug("Applying global scope for ADMIN role");
            }
            else if (role == CaseMemberRole.ADVISOR) {
                // Advisor sees only cases where they are assigned as advisor
                predicates.add(criteriaBuilder.equal(root.get("advisorMemberId"), memberId));
                log.debug("Applying advisor assignment filter for member {}", memberId);
            }
            else if (role == CaseMemberRole.ASSISTANT) {
                // Assistant sees only cases where they are assigned as assistant
                predicates.add(criteriaBuilder.equal(root.get("assistantMemberId"), memberId));
                log.debug("Applying assistant assignment filter for member {}", memberId);
            }
            else {
                // Unknown role - deny all access
                predicates.add(criteriaBuilder.disjunction()); // Always false
                log.warn("Unknown role {} - denying all access", role);
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * Get specification for searching cases with RLS
     * @param searchTerm Search term
     * @return Combined search and RLS specification
     */
    public Specification<LegalCase> getSearchSpecification(String searchTerm) {
        Specification<LegalCase> rlsSpec = getCaseAccessSpecification()
            // Only list C & C+ by main status: READY_TO_FILL cases appear in listings
            .and((root, query, cb) -> cb.equal(root.get("status"),
                    com.cosxai.legalcase.domain.CaseStatus.READY_TO_FILL));

        if (searchTerm == null || searchTerm.trim().isEmpty()) {
            return rlsSpec;
        }

        Specification<LegalCase> searchSpec = (root, query, criteriaBuilder) -> {
            String pattern = "%" + searchTerm.toLowerCase() + "%";
            return criteriaBuilder.or(criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get("description")), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get("clientName")), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get("visaType")), pattern));
        };

        return rlsSpec.and(searchSpec);
    }

    /**
     * Find all cases accessible to current user
     * @param pageable Pagination parameters
     * @return Page of accessible cases
     */
    public Page<LegalCase> findAccessibleCases(Pageable pageable) {
        Specification<LegalCase> spec = getCaseAccessSpecification();
        return legalCaseRepository.findAll(spec, pageable);
    }

    /**
     * Search cases with RLS filtering
     * @param searchTerm Search term
     * @param pageable Pagination parameters
     * @return Page of accessible cases matching search
     */
    public Page<LegalCase> searchAccessibleCases(String searchTerm, Pageable pageable) {
        Specification<LegalCase> spec = getSearchSpecification(searchTerm);
        return legalCaseRepository.findAll(spec, pageable);
    }

    /**
     * Check if a member is assigned to a case based on their role
     */
    private boolean isAssignedToCase(LegalCase legalCase, String memberId, CaseMemberRole role) {
        switch (role) {
            case ADVISOR:
                return memberId.equals(legalCase.getAdvisorMemberId());
            case ASSISTANT:
                return memberId.equals(legalCase.getAssistantMemberId());
            default:
                return false;
        }
    }

    /**
     * Log RLS decision for audit
     */
    public void logRlsDecision(String action, String caseId, boolean allowed) {
        if (log.isDebugEnabled()) {
            String memberId = securityContext.getCurrentMemberId().orElse("unknown");
            CaseMemberRole role = securityContext.getCurrentRole().orElse(null);
            log.debug("RLS Decision - Action: {}, Case: {}, Member: {}, Role: {}, Allowed: {}", action, caseId,
                    memberId, role != null ? role.getCode() : "none", allowed);
        }
    }

}
