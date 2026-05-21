package com.cosxai.legalcase.repository.base;

import com.cosxai.legalcase.domain.BaseMultiTenantEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

import java.util.List;
import java.util.Optional;

/**
 * Base repository interface for workspace-aware entities. Provides common query methods
 * with automatic workspace filtering.
 *
 * @param <T> The entity type, must extend BaseMultiTenantEntity
 * @param <ID> The ID type
 */
@NoRepositoryBean
public interface WorkspaceAwareRepository<T extends BaseMultiTenantEntity, ID> extends JpaRepository<T, ID> {

    /**
     * Find all entities in the current workspace
     */
    List<T> findAllByWorkspace();

    /**
     * Find all entities in the current workspace with pagination
     */
    Page<T> findAllByWorkspace(Pageable pageable);

    /**
     * Find entity by ID within the current workspace
     */
    Optional<T> findByIdAndWorkspace(ID id);

    /**
     * Count entities in the current workspace
     */
    long countByWorkspace();

    /**
     * Check if entity exists in the current workspace
     */
    boolean existsByIdAndWorkspace(ID id);

    /**
     * Delete entity by ID within the current workspace
     */
    void deleteByIdAndWorkspace(ID id);

}