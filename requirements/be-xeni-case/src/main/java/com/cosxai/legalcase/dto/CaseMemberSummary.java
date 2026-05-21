package com.cosxai.legalcase.dto;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

/**
 * Projection of a workspace member assigned to a legal case.
 */
@Value
@Builder
public class CaseMemberSummary {

    String workspaceMemberId;

    String userId;

    String name;

    String email;

    String role;

    Boolean active;

    LocalDateTime assignedAt;

}
