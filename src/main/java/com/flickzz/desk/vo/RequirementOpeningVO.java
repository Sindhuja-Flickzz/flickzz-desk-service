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
public class RequirementOpeningVO {

    private Long openingId;
    private String designation;
    private List<RequirementSkillVO> skills;
    private Integer yearsOfExperience;
    private Integer requiredResourceCount;
    private Long personResponsibleAgentId;
    private Integer proposalCount;
}
