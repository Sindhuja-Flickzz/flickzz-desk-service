package com.flickzz.desk.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentRequirementValidationVO {

    private Long requirementId;
    private String bpAgentEmail;
    private boolean matches;
    private Integer minimumExperience;
    private Integer maximumExperience;
    private List<AgentRequirementSkillMatchVO> skills;
}
