package com.cosxai.legalcase.specification;

import com.cosxai.legalcase.domain.LegalCase;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Specifications for building dynamic queries for LegalCase entities. This provides a
 * non-invasive way to build complex queries without modifying repository. Workspace
 * filtering is handled automatically by the framework.
 */
public class LegalCaseSpecifications {

    /**
     * Build a specification for searching cases by multiple fields
     * @param searchTerm The search term to look for
     * @return Specification for the search
     */
    public static Specification<LegalCase> searchByTerm(String searchTerm) {
        return (root, query, criteriaBuilder) -> {
            if (searchTerm == null || searchTerm.trim().isEmpty()) {
                return criteriaBuilder.conjunction(); // Always true
            }

            String searchPattern = "%" + searchTerm.toLowerCase() + "%";

            // Search in multiple fields
            List<Predicate> predicates = new ArrayList<>();

            // Search in title
            predicates.add(criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), searchPattern));

            // Search in client name
            predicates.add(criteriaBuilder.like(criteriaBuilder.lower(root.get("clientName")), searchPattern));

            // Search in case ID
            predicates.add(criteriaBuilder.like(criteriaBuilder.lower(root.get("id")), searchPattern));

            // OR all predicates
            return criteriaBuilder.or(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * Build a specification for filtering by workspace Note: This is usually not needed
     * as WorkspaceAwareRepository handles it automatically Only use this for explicit
     * workspace filtering (e.g., admin selecting a specific workspace)
     */
    public static Specification<LegalCase> byWorkspace(String workspaceId) {
        return (root, query, criteriaBuilder) -> {
            if (workspaceId == null || workspaceId.trim().isEmpty()) {
                return criteriaBuilder.conjunction();
            }
            return criteriaBuilder.equal(root.get("workspaceId"), workspaceId);
        };
    }

    /**
     * Combine search and workspace specifications
     * @param searchTerm The search term
     * @param workspaceId The workspace ID (optional)
     * @return Combined specification
     */
    public static Specification<LegalCase> searchInWorkspace(String searchTerm, String workspaceId) {
        Specification<LegalCase> spec = Specification.where(null);

        if (searchTerm != null && !searchTerm.trim().isEmpty()) {
            spec = spec.and(searchByTerm(searchTerm));
        }

        if (workspaceId != null && !workspaceId.trim().isEmpty()) {
            spec = spec.and(byWorkspace(workspaceId));
        }

        return spec;
    }

    /**
     * Build specification for active (non-deleted) cases
     */
    public static Specification<LegalCase> isActive() {
        return (root, query, criteriaBuilder) -> criteriaBuilder.isFalse(root.get("deleted"));
    }

    /**
     * Build specification for cases by status
     */
    public static Specification<LegalCase> byStatus(String status) {
        return (root, query, criteriaBuilder) -> {
            if (status == null || status.trim().isEmpty()) {
                return criteriaBuilder.conjunction();
            }
            return criteriaBuilder.equal(root.get("status"), status);
        };
    }

    /**
     * Build specification for cases by visa type
     */
    public static Specification<LegalCase> byVisaType(String visaType) {
        return (root, query, criteriaBuilder) -> {
            if (visaType == null || visaType.trim().isEmpty()) {
                return criteriaBuilder.conjunction();
            }
            return criteriaBuilder.equal(root.get("visaType"), visaType);
        };
    }

}