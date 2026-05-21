package com.cosxai.legalcase.client.messaging.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for email domain configuration
 *
 * @author system
 * @date 2025-10-04
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmailDomainResponse {

    /**
     * Email domain for inbound email routing Example: "ginkgoo.ai"
     */
    private String emailDomain;

}
