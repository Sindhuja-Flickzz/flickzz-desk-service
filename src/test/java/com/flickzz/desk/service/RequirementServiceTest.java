package com.flickzz.desk.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.time.Year;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.flickzz.desk.exception.FlickzzDeskException;
import com.flickzz.desk.model.AgentMaster;
import com.flickzz.desk.model.AgentSkillsMapping;
import com.flickzz.desk.model.BusinessPartner;
import com.flickzz.desk.model.CompanyMaster;
import com.flickzz.desk.model.RequirementMaster;
import com.flickzz.desk.model.RequirementSkillMapping;
import com.flickzz.desk.model.SkillMaster;
import com.flickzz.desk.repo.AgentMasterRepository;
import com.flickzz.desk.repo.AgentSkillsMappingRepository;
import com.flickzz.desk.repo.BusinessPartnerRepository;
import com.flickzz.desk.repo.CompanyMasterRepository;
import com.flickzz.desk.repo.RequirementMasterRepository;
import com.flickzz.desk.repo.SkillMasterRepository;
import com.flickzz.desk.vo.BusinessPartnerCompanyVO;
import com.flickzz.desk.vo.AgentRequirementValidationVO;
import com.flickzz.desk.vo.request.AgentRequirementValidationRequestVO;
import com.flickzz.desk.vo.RequirementMasterVO;
import com.flickzz.desk.vo.request.RequirementBusinessPartnerRequestVO;
import com.flickzz.desk.vo.request.RequirementRequestVO;
import com.flickzz.desk.vo.request.RequirementSkillRequestVO;
import com.flickzz.desk.vo.request.RequirementStatusRequestVO;

@ExtendWith(MockitoExtension.class)
class RequirementServiceTest {

    @Mock
    private RequirementMasterRepository requirementMasterRepository;

    @Mock
    private CompanyMasterRepository companyMasterRepository;

    @Mock
    private SkillMasterRepository skillMasterRepository;

    @Mock
    private BusinessPartnerRepository businessPartnerRepository;

    @Mock
    private AgentMasterRepository agentMasterRepository;

    @Mock
    private AgentSkillsMappingRepository agentSkillsMappingRepository;

    @InjectMocks
    private RequirementService requirementService;

    @Test
    void createsCompanyRequirementAndStoresUnmatchedSkillName() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(skillMasterRepository.findBySkillNameAndCompany_CompanyIdAndIsActiveTrue("Java", 7L))
                .thenReturn(Optional.empty());
        when(requirementMasterRepository.save(any(RequirementMaster.class))).thenAnswer(invocation -> {
            RequirementMaster saved = invocation.getArgument(0);
            saved.setRequirementId(21L);
            return saved;
        });

        RequirementMasterVO response = requirementService.createRequirement(RequirementRequestVO.builder()
                .companyId(7L)
                .requirementName("Backend Engineer")
                .requirementCode("REQ-001")
                .minimumExperience(2)
                .maximumExperience(5)
                .numberOfResources(3)
                .skills(java.util.List.of(RequirementSkillRequestVO.builder()
                        .skillName("Java")
                        .build()))
                .build());

        assertEquals(21L, response.getRequirementId());
        assertEquals(7L, response.getCompanyId());
        assertEquals("REQ-001", response.getRequirementCode());
        assertEquals(2, response.getMinimumExperience());
        assertEquals(5, response.getMaximumExperience());
        assertEquals(3, response.getNumberOfResources());
        assertNull(response.getSkills().get(0).getSkillId());
        assertEquals("Java", response.getSkills().get(0).getSkillName());
        verify(skillMasterRepository, never()).save(any(SkillMaster.class));
    }

    @Test
    void mapsExistingCompanySkillId() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        SkillMaster skill = SkillMaster.builder()
                .skillId(12L)
                .skillName("Java")
                .company(company)
                .isActive(true)
                .build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(skillMasterRepository.findBySkillNameAndCompany_CompanyIdAndIsActiveTrue("Java", 7L))
                .thenReturn(Optional.of(skill));
        when(requirementMasterRepository.save(any(RequirementMaster.class))).thenAnswer(invocation -> {
            RequirementMaster saved = invocation.getArgument(0);
            saved.setRequirementId(21L);
            return saved;
        });

        RequirementMasterVO response = requirementService.createRequirement(RequirementRequestVO.builder()
                .companyId(7L)
                .requirementName("Backend Engineer")
                .requirementCode("REQ-001")
                .minimumExperience(1)
                .maximumExperience(4)
                .numberOfResources(1)
                .skills(java.util.List.of(RequirementSkillRequestVO.builder()
                        .skillName("Java")
                        .build()))
                .build());

        assertEquals(12L, response.getSkills().get(0).getSkillId());
        assertEquals("Java", response.getSkills().get(0).getSkillName());
    }

    @Test
    void createsRequirementWithMinimumExperienceAndNoMaximum() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(requirementMasterRepository.save(any(RequirementMaster.class))).thenAnswer(invocation -> {
            RequirementMaster saved = invocation.getArgument(0);
            saved.setRequirementId(21L);
            return saved;
        });

        RequirementMasterVO response = requirementService.createRequirement(RequirementRequestVO.builder()
                .companyId(7L)
                .requirementName("Backend Engineer")
                .requirementCode("REQ-002")
                .minimumExperience(2)
                .numberOfResources(1)
                .build());

        assertEquals(2, response.getMinimumExperience());
        assertNull(response.getMaximumExperience());
    }

    @Test
    void rejectsRequirementCodeAlreadyUsedByCompany() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(requirementMasterRepository.existsByCompany_CompanyIdAndRequirementCode(7L, "REQ-001"))
                .thenReturn(true);

        RequirementRequestVO request = RequirementRequestVO.builder()
                .companyId(7L)
                .requirementName("Backend Engineer")
                .requirementCode("REQ-001")
                .minimumExperience(1)
                .maximumExperience(3)
                .numberOfResources(1)
                .build();

        assertThrows(FlickzzDeskException.class, () -> requirementService.createRequirement(request));
        verify(requirementMasterRepository, never()).save(any(RequirementMaster.class));
        verifyNoInteractions(skillMasterRepository);
    }

    @Test
    void rejectsInvalidRequirementExperienceBeforeAccessingRepositories() {
        RequirementRequestVO request = RequirementRequestVO.builder()
                .companyId(7L)
                .requirementName("Backend Engineer")
                .requirementCode("REQ-001")
                .minimumExperience(5)
                .maximumExperience(2)
                .numberOfResources(1)
                .skills(java.util.List.of(RequirementSkillRequestVO.builder()
                        .skillName("Java")
                        .build()))
                .build();

        assertThrows(FlickzzDeskException.class, () -> requirementService.createRequirement(request));
        verifyNoInteractions(skillMasterRepository, requirementMasterRepository);
        verifyNoInteractions(companyMasterRepository);
    }

    @Test
    void changesStatusForRequirementAndAllowsReactivation() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        RequirementMaster requirement = RequirementMaster.builder()
                .requirementId(21L)
                .company(company)
                .requirementName("Backend Engineer")
                .requirementCode("REQ-001")
                .minimumExperience(2)
                .numberOfResources(1)
                .isActive(false)
                .build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(requirementMasterRepository.findByRequirementIdAndCompany_CompanyId(21L, 7L))
                .thenReturn(Optional.of(requirement));
        when(requirementMasterRepository.save(requirement)).thenReturn(requirement);

        RequirementMasterVO response = requirementService.changeRequirementStatus(RequirementStatusRequestVO.builder()
                .requirementId(21L)
                .companyId(7L)
                .isActive(true)
                .updatedBy(5L)
                .isUpdaterAdmin(true)
                .build());

        assertEquals(true, response.getIsActive());
        assertEquals(5L, requirement.getUpdatedBy());
        assertEquals(true, requirement.getIsUpdaterAdmin());
    }

    @Test
    void generatesFirstRequirementCodeForCurrentYear() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(requirementMasterRepository.findAllByCompany_CompanyIdAndRequirementCodeStartingWith(
                7L, "REQ" + Year.now().getValue())).thenReturn(List.of());

        assertEquals("REQ" + Year.now().getValue() + "1", requirementService.getNextRequirementCode(7L));
    }

    @Test
    void generatesNextNumericRequirementSequenceForCurrentYear() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        String prefix = "REQ" + Year.now().getValue();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(requirementMasterRepository.findAllByCompany_CompanyIdAndRequirementCodeStartingWith(7L, prefix))
                .thenReturn(List.of(
                        RequirementMaster.builder().requirementCode(prefix + "9").build(),
                        RequirementMaster.builder().requirementCode(prefix + "10").build(),
                        RequirementMaster.builder().requirementCode("REQ20251").build()));

        assertEquals(prefix + "11", requirementService.getNextRequirementCode(7L));
    }

    @Test
    void returnsBusinessPartnerCompanyForRequirementOwnedByOrganization() {
        CompanyMaster organization = CompanyMaster.builder().companyId(7L).build();
        CompanyMaster firstBpCompany = CompanyMaster.builder().companyId(9L).companyName("BP Company").build();
        CompanyMaster secondBpCompany = CompanyMaster.builder().companyId(10L).companyName("Second BP").build();
        RequirementMaster requirement = RequirementMaster.builder().requirementId(21L).company(organization).build();
        BusinessPartner firstAssignment = BusinessPartner.builder()
                .businessPartnerId(30L)
                .company(organization)
                .mappedCompany(firstBpCompany)
                .refNo("REF-001")
                .build();
        BusinessPartner secondAssignment = BusinessPartner.builder()
                .businessPartnerId(29L)
                .company(organization)
                .mappedCompany(secondBpCompany)
                .refNo("REF-002")
                .build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(organization));
        when(requirementMasterRepository.findByRequirementIdAndCompany_CompanyId(21L, 7L))
                .thenReturn(Optional.of(requirement));
        when(businessPartnerRepository
                .findByCompany_CompanyIdAndRequirements_RequirementIdAndIsActiveTrueOrderByBusinessPartnerIdDesc(
                        7L, 21L))
                .thenReturn(List.of(firstAssignment, secondAssignment));

        List<BusinessPartnerCompanyVO> response = requirementService.getBusinessPartnerCompany(
                RequirementBusinessPartnerRequestVO.builder().requirementId(21L).orgId(7L).build());

        assertEquals(List.of(
                BusinessPartnerCompanyVO.builder().companyId(9L).companyName("BP Company").refNo("REF-001").build(),
                BusinessPartnerCompanyVO.builder().companyId(10L).companyName("Second BP").refNo("REF-002").build()),
                response);
    }

    @Test
    void rejectsRequirementNotOwnedByRequestedOrganization() {
        CompanyMaster organization = CompanyMaster.builder().companyId(7L).build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(organization));
        when(requirementMasterRepository.findByRequirementIdAndCompany_CompanyId(21L, 7L))
                .thenReturn(Optional.empty());

        assertThrows(FlickzzDeskException.class, () -> requirementService.getBusinessPartnerCompany(
                RequirementBusinessPartnerRequestVO.builder().requirementId(21L).orgId(7L).build()));

        verifyNoInteractions(businessPartnerRepository);
    }

    @Test
    void returnsEmptyListWhenRequirementHasNoActiveBusinessPartnerAssignment() {
        CompanyMaster organization = CompanyMaster.builder().companyId(7L).build();
        RequirementMaster requirement = RequirementMaster.builder().requirementId(21L).company(organization).build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(organization));
        when(requirementMasterRepository.findByRequirementIdAndCompany_CompanyId(21L, 7L))
                .thenReturn(Optional.of(requirement));
        when(businessPartnerRepository
                .findByCompany_CompanyIdAndRequirements_RequirementIdAndIsActiveTrueOrderByBusinessPartnerIdDesc(
                        7L, 21L))
                .thenReturn(List.of());

        assertEquals(List.of(), requirementService.getBusinessPartnerCompany(
                RequirementBusinessPartnerRequestVO.builder().requirementId(21L).orgId(7L).build()));
    }

    @Test
    void validatesAgentWhenEveryRequiredSkillAndExperienceMatches() {
        RequirementMaster requirement = requirementWithSkills("Java");
        AgentMaster agent = AgentMaster.builder().agentId(50L).mailId("dev@bp.com").build();
        SkillMaster java = SkillMaster.builder().skillId(12L).skillName("java").isActive(true).build();
        AgentSkillsMapping javaExperience = AgentSkillsMapping.builder()
                .agent(agent)
                .skill(java)
                .experienceYears(3)
                .experienceMonths(6)
                .isActive(true)
                .build();
        configureValidation(requirement, agent, List.of(javaExperience));

        List<AgentRequirementValidationVO> response = requirementService.validateAgentForRequirement(
                validationRequest());

        assertTrue(response.get(0).isMatches());
        assertEquals(1, response.get(0).getSkills().size());
        assertTrue(response.get(0).getSkills().get(0).isSkillMatched());
        assertTrue(response.get(0).getSkills().get(0).isExperienceMatched());
        assertEquals(3, response.get(0).getSkills().get(0).getExperienceYears());
    }

    @Test
    void doesNotValidateWhenAnyRequiredSkillIsMissingOrExperienceIsTooLow() {
        RequirementMaster requirement = requirementWithSkills("Java", "Python");
        AgentMaster agent = AgentMaster.builder().agentId(50L).mailId("dev@bp.com").build();
        SkillMaster java = SkillMaster.builder().skillId(12L).skillName("Java").isActive(true).build();
        AgentSkillsMapping javaExperience = AgentSkillsMapping.builder()
                .agent(agent)
                .skill(java)
                .experienceYears(1)
                .experienceMonths(11)
                .isActive(true)
                .build();
        configureValidation(requirement, agent, List.of(javaExperience));

        List<AgentRequirementValidationVO> response = requirementService.validateAgentForRequirement(
                validationRequest());

        assertFalse(response.get(0).isMatches());
        assertFalse(response.get(0).getSkills().get(0).isExperienceMatched());
        assertFalse(response.get(0).getSkills().get(1).isSkillMatched());
    }

    @Test
    void returnsValidityForEachRequestedAgentAndMarksUnknownAgentInvalid() {
        RequirementMaster requirement = requirementWithSkills("Java");
        AgentMaster agent = AgentMaster.builder().agentId(50L).mailId("dev@bp.com").build();
        SkillMaster java = SkillMaster.builder().skillId(12L).skillName("Java").isActive(true).build();
        AgentSkillsMapping javaExperience = AgentSkillsMapping.builder()
                .agent(agent)
                .skill(java)
                .experienceYears(3)
                .experienceMonths(0)
                .isActive(true)
                .build();
        configureValidation(requirement, agent, List.of(javaExperience));
        AgentRequirementValidationRequestVO request = validationRequest();
        request.setBpAgentEmails(List.of("dev@bp.com", "unknown@bp.com"));

        List<AgentRequirementValidationVO> responses =
                requirementService.validateAgentForRequirement(request);

        assertEquals(2, responses.size());
        assertEquals("dev@bp.com", responses.get(0).getBpAgentEmail());
        assertTrue(responses.get(0).isMatches());
        assertEquals("unknown@bp.com", responses.get(1).getBpAgentEmail());
        assertFalse(responses.get(1).isMatches());
    }

    private RequirementMaster requirementWithSkills(String... skillNames) {
        CompanyMaster organization = CompanyMaster.builder().companyId(7L).build();
        RequirementMaster requirement = RequirementMaster.builder()
                .requirementId(21L)
                .company(organization)
                .minimumExperience(2)
                .maximumExperience(5)
                .isActive(true)
                .build();
        requirement.setRequirementSkills(java.util.Arrays.stream(skillNames)
                .map(skillName -> RequirementSkillMapping.builder()
                        .requirement(requirement)
                        .skillName(skillName)
                        .build())
                .toList());
        return requirement;
    }

    private void configureValidation(RequirementMaster requirement, AgentMaster agent,
                                    List<AgentSkillsMapping> agentSkills) {
        CompanyMaster organization = CompanyMaster.builder().companyId(7L).isActive(true).build();
        CompanyMaster partnerCompany = CompanyMaster.builder().companyId(9L).isActive(true).build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(organization));
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(9L)).thenReturn(Optional.of(partnerCompany));
        when(requirementMasterRepository.findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(21L, 7L))
                .thenReturn(Optional.of(requirement));
        when(businessPartnerRepository
                .findByCompany_CompanyIdAndRequirements_RequirementIdAndIsActiveTrueOrderByBusinessPartnerIdDesc(
                        7L, 21L))
                .thenReturn(List.of(BusinessPartner.builder()
                        .mappedCompany(partnerCompany)
                        .build()));
        when(agentMasterRepository
                .findFirstByMailIdIgnoreCaseAndOrganization_CompanyIdAndIsActiveTrueOrderByAgentIdAsc(
                        "dev@bp.com", 9L))
                .thenReturn(Optional.of(agent));
        when(agentSkillsMappingRepository.findByAgentAgentIdAndIsActiveTrue(50L)).thenReturn(agentSkills);
    }

    private AgentRequirementValidationRequestVO validationRequest() {
        return AgentRequirementValidationRequestVO.builder()
                .requirementId(21L)
                .orgId(7L)
                .bpOrgId(9L)
                .bpAgentEmails(List.of("dev@bp.com"))
                .build();
    }
}
