package com.cosxai.legalcase.config.jpa;

import com.cosxai.core.common.utils.ContextUtils;
import org.springframework.data.domain.AuditorAware;

import java.util.Optional;

public class SpringSecurityAuditorAware implements AuditorAware<String> {

    private static final String CONTEXT_MEMBER_ID = "member_id";

    @Override
    public Optional<String> getCurrentAuditor() {
        return Optional.ofNullable(ContextUtils.get(CONTEXT_MEMBER_ID, String.class));
    }

}