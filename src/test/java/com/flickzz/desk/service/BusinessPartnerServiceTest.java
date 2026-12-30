package com.flickzz.desk.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.flickzz.desk.mapper.CommonMapper;
import com.flickzz.desk.model.BusinessPartner;
import com.flickzz.desk.model.CompanyMaster;
import com.flickzz.desk.model.RequirementMaster;
import com.flickzz.desk.repo.BusinessPartnerRepository;
import com.flickzz.desk.repo.CompanyMasterRepository;
import com.flickzz.desk.repo.RequirementMasterRepository;
import com.flickzz.desk.vo.BusinessPartnerVO;
import com.flickzz.desk.vo.request.CompanyMasterRequestVO;

import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class BusinessPartnerServiceTest {

    @Mock
    private CompanyMasterRepository companyMasterRepository;

    @Mock
    private BusinessPartnerRepository businessPartnerRepository;

    @Mock
    private RequirementMasterRepository requirementMasterRepository;

    @Mock
    private AuditService auditService;

    @Mock
    private CommonService commonService;

    @Mock
    private ObjectMapper objectMapper;

    @Spy
    private CommonMapper mapper = new CommonMapper();

    @InjectMocks
    private BusinessPartnerService businessPartnerService;

    @Test
    void createsBusinessPartnerWithRequirementIdsInRequestOrder() {
        CompanyMaster company = CompanyMaster.builder().companyId(1L).build();
        CompanyMaster mappedCompany = CompanyMaster.builder().companyId(2L).uid("BP-2").build();
        RequirementMaster firstRequirement = RequirementMaster.builder().requirementId(12L).build();
        RequirementMaster secondRequirement = RequirementMaster.builder().requirementId(34L).build();

        when(companyMasterRepository.findByUidAndIsActive("BP-2", true)).thenReturn(Optional.of(mappedCompany));
        when(companyMasterRepository.findById(1L)).thenReturn(Optional.of(company));
        when(businessPartnerRepository.getBusinessPartnerMapping(1L, 2L)).thenReturn(Optional.empty());
        when(requirementMasterRepository.findAllById(List.of(34L, 12L)))
                .thenReturn(List.of(firstRequirement, secondRequirement));
        when(commonService.loadUserNameByUserId(7L, true)).thenReturn("creator");
        when(businessPartnerRepository.save(any(BusinessPartner.class))).thenAnswer(invocation -> {
            BusinessPartner saved = invocation.getArgument(0);
            saved.setBusinessPartnerId(5L);
            return saved;
        });

        BusinessPartnerVO response = businessPartnerService.createBusinessPartner(CompanyMasterRequestVO.builder()
                .companyId(1L)
                .bpUid("BP-2")
                .createdBy(7L)
                .isCreatedByAdmin(true)
                .requirementIds(List.of(34L, 12L))
                .build());

        ArgumentCaptor<BusinessPartner> savedPartner = ArgumentCaptor.forClass(BusinessPartner.class);
        verify(businessPartnerRepository).save(savedPartner.capture());
        assertEquals(List.of(34L, 12L), savedPartner.getValue().getRequirements().stream()
                .map(RequirementMaster::getRequirementId).toList());
        assertEquals(List.of(34L, 12L), response.getRequirementIds());
    }
}
