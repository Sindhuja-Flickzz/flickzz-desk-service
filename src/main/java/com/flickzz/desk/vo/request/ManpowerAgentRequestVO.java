package com.flickzz.desk.vo.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManpowerAgentRequestVO {

    private String bpAgentEmail;
    private String companyEmail;
    private Boolean centralizedAccess;
}
