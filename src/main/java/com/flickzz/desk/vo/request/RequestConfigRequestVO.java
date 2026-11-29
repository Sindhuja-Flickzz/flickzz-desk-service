package com.flickzz.desk.vo.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RequestConfigRequestVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long configId;
    private String requestType; // RITM or INC
    private String requestPrefix; // Prefix for request number, e.g., RITM, INC
    private Long workItemId;
    private Integer revision;
    private Integer rangeFrom;
    private Integer rangeTo;
    private Boolean calculateBackward;
    private Integer callHorizonPercentage;
    private Integer callHorizonDays;
    private Long orgId;
    private Boolean isActive;
    private Long createdBy;
    private Long updatedBy;
    private Boolean isCreatedByAdmin;
    private Boolean isUpdatedByAdmin;
}
