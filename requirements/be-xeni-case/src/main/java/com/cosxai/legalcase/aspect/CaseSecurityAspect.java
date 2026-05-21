package com.cosxai.legalcase.aspect;

import com.cosxai.legalcase.annotation.RequireCaseRls;
import com.cosxai.legalcase.service.CaseRlsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;

/**
 * Aspect for enforcing Row-Level Security (RLS) on case data access Ensures users can
 * only access cases based on their role and assignments
 *
 * Note: Operation permissions (CREATE, UPDATE, DELETE) are handled by RBAC gateway
 */
@Slf4j
@Aspect
@Component
@Order(1) // Execute before transaction aspects
@RequiredArgsConstructor
public class CaseSecurityAspect {

    private final CaseRlsService caseRlsService;

    /**
     * Enforce Row-Level Security for case data access Validates that the user can access
     * the requested case based on their role and assignments
     */
    @Before("@annotation(requireCaseRls)")
    public void checkCaseRls(JoinPoint joinPoint, RequireCaseRls requireCaseRls) {
        String caseId = extractParameter(joinPoint, requireCaseRls.caseIdParam(), String.class);

        if (caseId == null) {
            throw new IllegalArgumentException(
                    "Case ID parameter '" + requireCaseRls.caseIdParam() + "' not found in method signature");
        }

        boolean hasAccess = caseRlsService.canAccessCase(caseId);

        if (requireCaseRls.auditLog()) {
            caseRlsService.logRlsDecision("ACCESS", caseId, hasAccess);
        }

        if (!hasAccess) {
            throw new SecurityException("Access denied to case: " + caseId);
        }
    }

    /**
     * Extract parameter value from method arguments by name
     */
    @SuppressWarnings("unchecked")
    private <T> T extractParameter(JoinPoint joinPoint, String paramName, Class<T> paramType) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        Parameter[] parameters = method.getParameters();
        Object[] args = joinPoint.getArgs();

        for (int i = 0; i < parameters.length; i++) {
            Parameter param = parameters[i];

            // Check if parameter has matching name
            if (param.getName().equals(paramName)
                    || (param.isAnnotationPresent(org.springframework.web.bind.annotation.PathVariable.class)
                            && param.getAnnotation(org.springframework.web.bind.annotation.PathVariable.class)
                                .value()
                                .equals(paramName))) {

                Object value = args[i];
                if (value != null && paramType.isAssignableFrom(value.getClass())) {
                    return (T) value;
                }
            }
        }

        // Also check for @PathVariable without explicit name
        for (int i = 0; i < parameters.length; i++) {
            if (parameters[i].getName().equals(paramName)) {
                Object value = args[i];
                if (value != null && paramType.isAssignableFrom(value.getClass())) {
                    return (T) value;
                }
            }
        }

        return null;
    }

}