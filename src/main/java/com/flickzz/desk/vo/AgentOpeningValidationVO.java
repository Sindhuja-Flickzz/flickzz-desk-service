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
public class AgentOpeningValidationVO {

    private Long agentId;
    private String agentName;
    private String bpAgentEmail;
    private boolean matches;
    private Integer minimumExperience;
    private List<AgentRequirementSkillMatchVO> skills;
}
