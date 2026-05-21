package com.cosxai.legalcase.annotation;

import java.lang.annotation.*;

/**
 * Annotation to indicate that a repository method should automatically apply workspace
 * filtering. When applied, the method will only return data belonging to the current
 * workspace context.
 *
 * Usage: - Apply to repository methods that need workspace isolation - Can be disabled
 * for admin operations using 'enabled = false' - Works with Spring Data JPA repositories
 *
 * @author Ginkgoo AI
 */
@Target({ ElementType.METHOD, ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface WorkspaceFilter {

    /**
     * Whether workspace filtering is enabled. Set to false for admin operations that need
     * cross-workspace access.
     */
    boolean enabled() default true;

    /**
     * The parameter name that contains the workspace ID to use for filtering. If not
     * specified, uses the current context workspace.
     */
    String workspaceParam() default "";

    /**
     * Whether to throw an exception if no workspace context is found. If false, returns
     * all data when no context is available (admin mode).
     */
    boolean required() default true;

}