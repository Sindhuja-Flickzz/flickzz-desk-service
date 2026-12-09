package com.flickzz.desk.vo;

import java.io.Serializable;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceMasterVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long serviceId;
    private String serviceName;
    private Long companyId;
    private Boolean isActive;
    private Long createdBy;
    private Long updatedBy;
    private Boolean isCreatedByAdmin;
    private Boolean isUpdatedByAdmin;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
