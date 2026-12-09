package com.flickzz.desk.vo.request;

import java.io.Serializable;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceMasterCreateRequestVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private List<String> serviceName;
    private Long companyId;
    private Boolean isActive;
    private Long createdBy;
    private Boolean isCreatedByAdmin;
}
