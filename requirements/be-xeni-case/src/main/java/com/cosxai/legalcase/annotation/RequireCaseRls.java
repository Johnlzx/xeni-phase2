package com.cosxai.legalcase.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Row-Level Security annotation for case data access
 *
 * This annotation ensures that data access is filtered based on user's role and
 * assignments: - ADMIN: Can access all cases in workspace (no filtering) - ADVISOR: Can
 * only access cases where they are assigned as advisor - ASSISTANT: Can only access cases
 * where they are assigned as assistant
 *
 * Note: This is ONLY for data filtering (RLS), not for operation permissions. Operation
 * permissions (CREATE, UPDATE, DELETE) are handled by RBAC gateway.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireCaseRls {

    /**
     * Parameter name containing the case ID Default is "id"
     */
    String caseIdParam() default "id";

    /**
     * Whether to log the RLS check for audit
     */
    boolean auditLog() default true;

}