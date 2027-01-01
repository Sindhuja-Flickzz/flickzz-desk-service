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
public class AgentOpeningsValidationRequestVO {

    private Long requirementId;
    private Long partnerOrgId;
    private Long requirementOrgId;
    private List<OpeningAgentValidationRequestVO> openings;
    private Long createdBy;
    private Boolean isCreatedByAdmin;
}
