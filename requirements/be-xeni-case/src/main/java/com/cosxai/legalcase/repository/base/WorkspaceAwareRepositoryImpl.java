package com.cosxai.legalcase.repository.base;

import com.cosxai.core.common.utils.ContextUtils;
import com.cosxai.legalcase.domain.BaseMultiTenantEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Implementation of workspace-aware repository with automatic filtering. Extends
 * SimpleJpaRepository to provide workspace-scoped operations.
 *
 * @param <T> The entity type
 * @param <ID> The ID type
 */
@Transactional(readOnly = true)
public class WorkspaceAwareRepositoryImpl<T extends BaseMultiTenantEntity, ID> extends SimpleJpaRepository<T, ID>
        implements WorkspaceAwareRepository<T, ID> {

    private final EntityManager entityManager;

    private final Class<T> domainClass;

    public WorkspaceAwareRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
        super(entityInformation, entityManager);
        this.entityManager = entityManager;
        this.domainClass = entityInformation.getJavaType();
    }

    /**
     * Get current workspace ID from context
     */
    private String getCurrentWorkspaceId() {
        return ContextUtils.getWorkspaceId();
    }

    /**
     * Create workspace predicate for queries
     */
    private Predicate createWorkspacePredicate(CriteriaBuilder cb, Root<T> root) {
        String workspaceId = getCurrentWorkspaceId();
        if (workspaceId == null) {
            // No workspace context - return all (admin mode)
            return cb.conjunction();
        }
        return cb.equal(root.get("workspaceId"), workspaceId);
    }

    @Override
    public List<T> findAllByWorkspace() {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<T> query = cb.createQuery(domainClass);
        Root<T> root = query.from(domainClass);

        query.select(root).where(createWorkspacePredicate(cb, root));

        return entityManager.createQuery(query).getResultList();
    }

    @Override
    public Page<T> findAllByWorkspace(Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();

        // Count query
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<T> countRoot = countQuery.from(domainClass);
        countQuery.select(cb.count(countRoot)).where(createWorkspacePredicate(cb, countRoot));
        Long total = entityManager.createQuery(countQuery).getSingleResult();

        // Data query
        CriteriaQuery<T> dataQuery = cb.createQuery(domainClass);
        Root<T> dataRoot = dataQuery.from(domainClass);
        dataQuery.select(dataRoot).where(createWorkspacePredicate(cb, dataRoot));

        TypedQuery<T> typedQuery = entityManager.createQuery(dataQuery);
        typedQuery.setFirstResult((int) pageable.getOffset());
        typedQuery.setMaxResults(pageable.getPageSize());

        List<T> content = typedQuery.getResultList();

        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public Optional<T> findByIdAndWorkspace(ID id) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<T> query = cb.createQuery(domainClass);
        Root<T> root = query.from(domainClass);

        Predicate idPredicate = cb.equal(root.get("id"), id);
        Predicate workspacePredicate = createWorkspacePredicate(cb, root);

        query.select(root).where(cb.and(idPredicate, workspacePredicate));

        List<T> results = entityManager.createQuery(query).getResultList();
        return results.isEmpty() ? Optional.empty() : Optional.of(results.get(0));
    }

    @Override
    public long countByWorkspace() {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<T> root = query.from(domainClass);

        query.select(cb.count(root)).where(createWorkspacePredicate(cb, root));

        return entityManager.createQuery(query).getSingleResult();
    }

    @Override
    public boolean existsByIdAndWorkspace(ID id) {
        return findByIdAndWorkspace(id).isPresent();
    }

    @Override
    @Transactional
    public void deleteByIdAndWorkspace(ID id) {
        findByIdAndWorkspace(id).ifPresent(this::delete);
    }

    /**
     * Override standard findById to add workspace check
     */
    @Override
    public Optional<T> findById(ID id) {
        String workspaceId = getCurrentWorkspaceId();
        if (workspaceId == null) {
            // Admin mode - no filtering
            return super.findById(id);
        }
        return findByIdAndWorkspace(id);
    }

    /**
     * Override standard findAll to add workspace filtering
     */
    @Override
    public List<T> findAll() {
        String workspaceId = getCurrentWorkspaceId();
        if (workspaceId == null) {
            // Admin mode - no filtering
            return super.findAll();
        }
        return findAllByWorkspace();
    }

    /**
     * Override standard findAll with pagination to add workspace filtering
     */
    @Override
    public Page<T> findAll(Pageable pageable) {
        String workspaceId = getCurrentWorkspaceId();
        if (workspaceId == null) {
            // Admin mode - no filtering
            return super.findAll(pageable);
        }
        return findAllByWorkspace(pageable);
    }

    /**
     * Override findAll with Specification to add workspace filtering This ensures that
     * Specification-based queries also get workspace filtering
     */
    @Override
    public Page<T> findAll(Specification<T> spec, Pageable pageable) {
        String workspaceId = getCurrentWorkspaceId();
        if (workspaceId == null) {
            // Admin mode - no filtering
            return super.findAll(spec, pageable);
        }

        // Create workspace specification
        Specification<T> workspaceSpec = (root, query, cb) -> cb.equal(root.get("workspaceId"), workspaceId);

        // Combine with existing specification
        Specification<T> combinedSpec = spec == null ? workspaceSpec : spec.and(workspaceSpec);

        return super.findAll(combinedSpec, pageable);
    }

    /**
     * Override findAll with Specification (no pagination) to add workspace filtering
     */
    @Override
    public List<T> findAll(Specification<T> spec) {
        String workspaceId = getCurrentWorkspaceId();
        if (workspaceId == null) {
            // Admin mode - no filtering
            return super.findAll(spec);
        }

        // Create workspace specification
        Specification<T> workspaceSpec = (root, query, cb) -> cb.equal(root.get("workspaceId"), workspaceId);

        // Combine with existing specification
        Specification<T> combinedSpec = spec == null ? workspaceSpec : spec.and(workspaceSpec);

        return super.findAll(combinedSpec);
    }

    /**
     * Override findOne with Specification to add workspace filtering
     */
    @Override
    public Optional<T> findOne(Specification<T> spec) {
        String workspaceId = getCurrentWorkspaceId();
        if (workspaceId == null) {
            // Admin mode - no filtering
            return super.findOne(spec);
        }

        // Create workspace specification
        Specification<T> workspaceSpec = (root, query, cb) -> cb.equal(root.get("workspaceId"), workspaceId);

        // Combine with existing specification
        Specification<T> combinedSpec = spec == null ? workspaceSpec : spec.and(workspaceSpec);

        return super.findOne(combinedSpec);
    }

    /**
     * Override count with Specification to add workspace filtering
     */
    @Override
    public long count(Specification<T> spec) {
        String workspaceId = getCurrentWorkspaceId();
        if (workspaceId == null) {
            // Admin mode - no filtering
            return super.count(spec);
        }

        // Create workspace specification
        Specification<T> workspaceSpec = (root, query, cb) -> cb.equal(root.get("workspaceId"), workspaceId);

        // Combine with existing specification
        Specification<T> combinedSpec = spec == null ? workspaceSpec : spec.and(workspaceSpec);

        return super.count(combinedSpec);
    }

    /**
     * Override exists with Specification to add workspace filtering
     */
    @Override
    public boolean exists(Specification<T> spec) {
        String workspaceId = getCurrentWorkspaceId();
        if (workspaceId == null) {
            // Admin mode - no filtering
            return super.exists(spec);
        }

        // Create workspace specification
        Specification<T> workspaceSpec = (root, query, cb) -> cb.equal(root.get("workspaceId"), workspaceId);

        // Combine with existing specification
        Specification<T> combinedSpec = spec == null ? workspaceSpec : spec.and(workspaceSpec);

        return super.exists(combinedSpec);
    }

}