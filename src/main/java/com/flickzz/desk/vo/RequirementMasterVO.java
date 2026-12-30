package com.flickzz.desk.vo;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequirementMasterVO {

    private Long requirementId;
    private Long companyId;
    private String requirementName;
    private String requirementCode;
    private Integer minimumExperience;
    private Integer maximumExperience;
    private Integer numberOfResources;
    private Boolean isActive;
    private List<RequirementOpeningVO> openings;
}
