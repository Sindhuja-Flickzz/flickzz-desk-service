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
public class ManpowerAssignmentRequestVO {

    private Long requirementId;
    private Long orgId;
    private Long bpOrgId;
    private List<ManpowerAgentRequestVO> agents;
}
