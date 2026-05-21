package com.cosxai.legalcase.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Enum for case member roles Defines the different roles that workspace members can have
 * in a legal case
 */
@Getter
@RequiredArgsConstructor
public enum CaseMemberRole {

    ADVISOR("ADVISOR", "Legal Advisor"), ASSISTANT("ASSISTANT", "Legal Assistant"), ADMIN("ADMIN", "Legal Admin");

    private final String code;

    private final String displayName;

    /**
     * Get CaseMemberRole by code
     * @param code the role code
     * @return CaseMemberRole or null if not found
     */
    public static CaseMemberRole fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (CaseMemberRole role : values()) {
            if (role.code.equalsIgnoreCase(code)) {
                return role;
            }
        }
        return null;
    }

}