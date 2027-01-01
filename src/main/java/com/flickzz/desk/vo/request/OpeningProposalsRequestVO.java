package com.flickzz.desk.vo.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpeningProposalsRequestVO {

    private Long openingId;
    private Long partnerOrgId;
    private String search;
    private Integer page;
    private Integer size;
}
