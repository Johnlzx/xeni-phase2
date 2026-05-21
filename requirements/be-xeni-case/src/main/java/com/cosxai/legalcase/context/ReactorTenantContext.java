package com.cosxai.legalcase.context;

import reactor.util.context.Context;

import java.util.function.Function;

/**
 * Utilities for writing tenant context (workspace/member) into Reactor Context.
 */
public final class ReactorTenantContext {

    private ReactorTenantContext() {
    }

    public static final String CTX_WORKSPACE_ID = "workspace_id";

    public static final String CTX_MEMBER_ID = "member_id";

    /**
     * Convenience helper for contextWrite.
     *
     * CRITICAL: Always puts the key into context, even if value is null. This ensures
     * that null values properly override previous workspace values, preventing
     * workspace_id pollution across requests.
     */
    public static Function<Context, Context> with(String workspaceId, String memberId) {
        return ctx -> {
            Context updated = ctx;
            // CRITICAL FIX: Always put the key, even if value is null
            // This ensures null values clear previous workspace context
            // Previous bug: if (workspaceId != null) check prevented clearing
            updated = updated.put(CTX_WORKSPACE_ID, workspaceId);
            updated = updated.put(CTX_MEMBER_ID, memberId);
            return updated;
        };
    }

}
