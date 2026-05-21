package com.cosxai.legalcase.dto;

import com.cosxai.core.common.enums.WorkspaceRole;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StatisticsByRoleDto {

    private String memberId;

    private Long manageCaseCount;

}
