package com.flickzz.desk.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BusinessPartnerVO implements Serializable {

    private static final long serialVersionUID = 1L;
    private Long businessPartnerId;
    private CompanyMasterVO company;
    private CompanyMasterVO mappedCompany;
    private Boolean isServiceProvider;
    private Boolean isRequestor;
    private Boolean isBoth;
    private Integer callHorizon;
    private Date validFrom;
    private Date validTo;
    private Integer version;
    private String refNo;
    private Date refDate;
    private List<RequirementMasterVO> requirements;
    private Boolean isActive;
    private Long createdBy;
    private Long updatedBy;
    private Boolean isCreatedByAdmin;
    private Boolean isUpdatedByAdmin;
}
