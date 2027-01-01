package com.flickzz.desk.vo.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequirementProposalRequestVO {

    private Long partnerOrgId;
    private Long requirementId;
    private String search;
    private Integer page;
    private Integer size;
}
