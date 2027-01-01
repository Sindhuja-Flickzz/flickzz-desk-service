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
public class ProposedRequirementVO {

    private Long requirementId;
    private String requirementName;
    private String requirementCode;
    private Long requirementOrgId;
    private String requirementOrgName;
    private String proposedByName;
    private Integer minimumExperience;
    private Integer maximumExperience;
    private Integer numberOfResources;
    private Boolean isActive;
    private List<RequirementOpeningVO> openings;
}
