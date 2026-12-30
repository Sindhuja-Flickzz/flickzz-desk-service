package com.flickzz.desk.vo.request;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequirementRequestVO {

    private Long requirementId;
    private Long companyId;
    private String requirementName;
    private String requirementCode;
    private Integer minimumExperience;
    private Integer maximumExperience;
    private Integer numberOfResources;
    private List<RequirementOpeningRequestVO> openings;
    private Long createdBy;
    private Long updatedBy;
    private Boolean isCreatorAdmin;
    private Boolean isUpdaterAdmin;
}
