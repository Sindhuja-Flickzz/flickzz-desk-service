package com.flickzz.desk.vo.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequirementOpeningRequestVO {

    private String designation;
    private List<RequirementSkillRequestVO> skills;
    private Integer yearsOfExperience;
    private Integer requiredResourceCount;
    private Long personResponsibleAgentId;
}
