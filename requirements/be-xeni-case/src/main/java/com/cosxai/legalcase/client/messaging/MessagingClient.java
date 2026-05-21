package com.cosxai.legalcase.client.messaging;

import com.cosxai.core.common.config.FeignConfig;
import com.cosxai.legalcase.client.messaging.dto.EmailDomainResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Messaging service Feign client for fetching email configuration
 *
 * @author system
 * @date 2025-10-04
 */
@FeignClient(name = "be-core-messaging", configuration = FeignConfig.class)
public interface MessagingClient {

    /**
     * Get the email domain configured for inbound email routing
     * @return Email domain configuration
     */
    @GetMapping("/messaging/internal/config/email-domain")
    EmailDomainResponse getEmailDomain();

}