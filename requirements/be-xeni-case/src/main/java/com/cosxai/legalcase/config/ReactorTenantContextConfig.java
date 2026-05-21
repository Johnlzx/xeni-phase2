package com.cosxai.legalcase.config;

import com.cosxai.core.common.utils.ContextUtils;
import lombok.extern.slf4j.Slf4j;
import org.reactivestreams.Subscription;
import org.springframework.context.annotation.Configuration;
import reactor.core.CoreSubscriber;
import reactor.core.Scannable;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Operators;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * Bridge Reactor Context -> ThreadLocal(ContextUtils) globally.
 *
 * Registers a lift hook that, for every signal, reads keys from Reactor Context and sets
 * ThreadLocal before delegating to downstream, then restores the previous values.
 *
 * This eliminates reliance on ad-hoc restore calls and prevents cross-request leakage.
 */
@Configuration
@Slf4j
public class ReactorTenantContextConfig {

    public static final String CTX_WORKSPACE_ID = "workspace_id";

    public static final String CTX_MEMBER_ID = "member_id";

    private static final String HOOK_KEY = "tenant-context-bridge";

    @PostConstruct
    public void registerHook() {
        // Idempotent registration (Hooks keyed). If duplicate, Reactor will replace.
        Hooks.onEachOperator(HOOK_KEY,
                Operators.lift((scannable, subscriber) -> new TenantContextLifter<>(subscriber)));
        log.info("Registered Reactor tenant context bridge hook: {}", HOOK_KEY);
    }

    @PreDestroy
    public void removeHook() {
        Hooks.resetOnEachOperator(HOOK_KEY);
        log.info("Removed Reactor tenant context bridge hook: {}", HOOK_KEY);
    }

    /**
     * Subscriber wrapper that sets ContextUtils values from Reactor Context for each
     * signal.
     */
    static final class TenantContextLifter<T> implements CoreSubscriber<T>, Scannable {

        private final CoreSubscriber<T> actual;

        TenantContextLifter(CoreSubscriber<T> actual) {
            this.actual = actual;
        }

        @Override
        public void onSubscribe(Subscription s) {
            withTenantContext(() -> actual.onSubscribe(s));
        }

        @Override
        public void onNext(T t) {
            withTenantContext(() -> actual.onNext(t));
        }

        @Override
        public void onError(Throwable t) {
            withTenantContext(() -> actual.onError(t));
        }

        @Override
        public void onComplete() {
            withTenantContext(actual::onComplete);
        }

        private void withTenantContext(Runnable action) {
            // Snapshot previous
            String prevWorkspace = ContextUtils.getWorkspaceId();
            String prevMember = ContextUtils.get("member_id", String.class);

            try {
                // Apply from Reactor Context if present
                var ctx = actual.currentContext();
                if (ctx.hasKey(CTX_WORKSPACE_ID)) {
                    String ws = ctx.get(CTX_WORKSPACE_ID);
                    // CRITICAL FIX: Always set the value, even if null
                    // This ensures ThreadLocal is cleared when workspace should be null
                    // Previous bug: if (ws != null) check prevented clearing null values
                    // causing workspace_id pollution across requests
                    ContextUtils.set(CTX_WORKSPACE_ID, ws);
                }
                if (ctx.hasKey(CTX_MEMBER_ID)) {
                    String member = ctx.get(CTX_MEMBER_ID);
                    // CRITICAL FIX: Always set the value, even if null
                    // This ensures ThreadLocal is cleared when member_id should be null
                    ContextUtils.set(CTX_MEMBER_ID, member);
                }
                action.run();
            }
            finally {
                // Restore previous values to avoid leaking across signals
                if (prevWorkspace != null) {
                    ContextUtils.set(CTX_WORKSPACE_ID, prevWorkspace);
                }
                else {
                    // Clear if there was no previous workspace
                    ContextUtils.set(CTX_WORKSPACE_ID, null);
                }

                if (prevMember != null) {
                    ContextUtils.set(CTX_MEMBER_ID, prevMember);
                }
                else {
                    ContextUtils.set(CTX_MEMBER_ID, null);
                }
            }
        }

        // Scannable/Context delegation
        @Override
        public reactor.util.context.Context currentContext() {
            return actual.currentContext();
        }

        @Override
        public Object scanUnsafe(Attr key) {
            return Scannable.from(actual).scanUnsafe(key);
        }

    }

}
