package com.flickzz.desk.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentRequirementSkillMatchVO {

    private String skillName;
    private boolean skillMatched;
    private boolean experienceMatched;
    private Integer experienceYears;
    private Integer experienceMonths;
}
