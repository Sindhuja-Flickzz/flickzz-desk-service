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
public class OpeningAgentsValidationVO {

    private Long openingId;
    private String designation;
    private Integer requiredResourceCount;
    private List<AgentOpeningValidationVO> agents;
}
