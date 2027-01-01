package com.flickzz.desk.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequirementResourceProposalVO {

    private Long proposalId;
    private Long requirementId;
    private Long openingId;
    private Long requirementOrgId;
    private Long partnerOrgId;
    private Long partnerAgentId;
    private Boolean matches;
    private JsonNode proposalDetails;
    private Boolean isActive;
    private Long createdBy;
    private Long updatedBy;
    private Boolean isCreatorAdmin;
    private Boolean isUpdaterAdmin;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
