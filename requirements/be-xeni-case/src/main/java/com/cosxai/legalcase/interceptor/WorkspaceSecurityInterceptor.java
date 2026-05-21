// package com.cosxai.legalcase.interceptor;
//
// import com.cosxai.core.common.utils.ContextUtils;
// import jakarta.servlet.http.HttpServletRequest;
// import jakarta.servlet.http.HttpServletResponse;
// import lombok.extern.slf4j.Slf4j;
// import org.springframework.security.core.Authentication;
// import org.springframework.security.core.GrantedAuthority;
// import org.springframework.security.core.context.SecurityContextHolder;
// import org.springframework.stereotype.Component;
// import org.springframework.web.servlet.HandlerInterceptor;
// import org.springframework.web.servlet.ModelAndView;
//
// import java.util.Collection;
//
/// **
// * Interceptor to handle workspace security context.
// * Sets up workspace context based on request parameters or user permissions.
// */
// @Component
// @Slf4j
// public class WorkspaceSecurityInterceptor implements HandlerInterceptor {
//
// private static final String WORKSPACE_ID_PARAM = "workspaceId";
// private static final String WORKSPACE_HEADER = "X-Workspace-Id";
// private static final String ADMIN_ROLE = "ROLE_ADMIN";
// private static final String BIZOPS_ROLE = "ROLE_BIZOPS";
//
// @Override
// public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
// Object handler) {
// // Extract workspace ID from various sources
// String workspaceId = extractWorkspaceId(request);
//
// // Check if user has admin/bizops privileges
// boolean isAdminOrBizops = hasAdminOrBizopsRole();
//
// if (workspaceId != null) {
// // Set workspace context
// ContextUtils.get().put(ContextUtils.WORKSPACE_ID, workspaceId);
// log.debug("Workspace context set to: {}", workspaceId);
// } else if (isAdminOrBizops) {
// // Admin/Bizops users can access without workspace context
// log.debug("Admin/Bizops access without workspace context");
// } else {
// // Regular users must have workspace context
// log.warn("No workspace context for non-admin user");
// // In production, you might want to return 403 here
// }
//
// return true;
// }
//
// @Override
// public void postHandle(HttpServletRequest request, HttpServletResponse response,
// Object handler, ModelAndView modelAndView) {
// // No post-processing needed
// }
//
// @Override
// public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
// Object handler, Exception ex) {
// // Clear workspace context after request completion
// ContextUtils.get().remove(ContextUtils.WORKSPACE_ID);
// log.debug("Workspace context cleared");
// }
//
// /**
// * Extract workspace ID from request
// */
// private String extractWorkspaceId(HttpServletRequest request) {
// // Priority 1: Request parameter
// String workspaceId = request.getParameter(WORKSPACE_ID_PARAM);
// if (workspaceId != null && !workspaceId.trim().isEmpty()) {
// return workspaceId;
// }
//
// // Priority 2: Request header
// workspaceId = request.getHeader(WORKSPACE_HEADER);
// if (workspaceId != null && !workspaceId.trim().isEmpty()) {
// return workspaceId;
// }
//
// // Priority 3: From JWT token claims (if available)
// // This would require parsing JWT claims
// workspaceId = extractWorkspaceFromJwt();
//
// return workspaceId;
// }
//
// /**
// * Extract workspace ID from JWT token claims
// */
// private String extractWorkspaceFromJwt() {
// return com.cosxai.legalcase.config.WorkspaceContextConfig.extractWorkspaceFromJwt();
// }
//
// /**
// * Check if current user has admin or bizops role
// */
// private boolean hasAdminOrBizopsRole() {
// Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
// if (authentication == null) {
// return false;
// }
//
// Collection<? extends GrantedAuthority> authorities = authentication.getAuthorities();
// return authorities.stream()
// .anyMatch(auth -> ADMIN_ROLE.equals(auth.getAuthority()) ||
// BIZOPS_ROLE.equals(auth.getAuthority()));
// }
// }