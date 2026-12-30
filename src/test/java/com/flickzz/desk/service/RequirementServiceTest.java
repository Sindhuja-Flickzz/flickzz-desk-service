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
import com.flickzz.desk.exception.FlickzzDeskErrorCodes;
import com.flickzz.desk.mapper.CommonMapper;
import com.flickzz.desk.model.AgentMaster;
import com.flickzz.desk.model.AgentSkillsMapping;
import com.flickzz.desk.model.BusinessPartner;
import com.flickzz.desk.model.CompanyMaster;
import com.flickzz.desk.model.RequirementMaster;
import com.flickzz.desk.model.RequirementOpening;
import com.flickzz.desk.model.RequirementOpeningSkillMapping;
import com.flickzz.desk.model.SkillMaster;
import com.flickzz.desk.model.User;
import com.flickzz.desk.repo.AgentMasterRepository;
import com.flickzz.desk.repo.AgentSkillsMappingRepository;
import com.flickzz.desk.repo.BusinessPartnerRepository;
import com.flickzz.desk.repo.CompanyMasterRepository;
import com.flickzz.desk.repo.RequirementMasterRepository;
import com.flickzz.desk.repo.SkillMasterRepository;
import com.flickzz.desk.vo.BusinessPartnerCompanyVO;
import com.flickzz.desk.vo.AgentRequirementValidationVO;
import com.flickzz.desk.vo.AgentMasterVO;
import com.flickzz.desk.vo.request.AgentRequirementValidationRequestVO;
import com.flickzz.desk.vo.RequirementMasterVO;
import com.flickzz.desk.vo.request.RequirementBusinessPartnerRequestVO;
import com.flickzz.desk.vo.request.ManpowerAgentRequestVO;
import com.flickzz.desk.vo.request.ManpowerAssignmentRequestVO;
import com.flickzz.desk.vo.request.RequirementOpeningRequestVO;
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

    @Mock
    private CommonMapper commonMapper;

    @InjectMocks
    private RequirementService requirementService;

    @Test
    void createsCompanyRequirementWithoutRootLevelSkills() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(requirementMasterRepository.saveAndFlush(any(RequirementMaster.class))).thenAnswer(invocation -> {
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
                .build());

        assertEquals(21L, response.getRequirementId());
        assertEquals(7L, response.getCompanyId());
        assertEquals("REQ-001", response.getRequirementCode());
        assertEquals(2, response.getMinimumExperience());
        assertEquals(5, response.getMaximumExperience());
        assertEquals(3, response.getNumberOfResources());
        assertTrue(response.getOpenings().isEmpty());
        verify(skillMasterRepository, never()).save(any(SkillMaster.class));
    }

    @Test
    void createsRequirementOpeningsWithSkillsAndResponsibleAgent() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        SkillMaster existingSkill = SkillMaster.builder()
                .skillId(9L)
                .skillName("Python")
                .company(company)
                .isActive(true)
                .build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(skillMasterRepository.findBySkillNameAndCompany_CompanyIdAndIsActiveTrue("Java", 7L))
                .thenReturn(Optional.empty());
        when(skillMasterRepository.findBySkillIdAndCompany_CompanyIdAndIsActiveTrue(9L, 7L))
                .thenReturn(Optional.of(existingSkill));
        when(requirementMasterRepository.saveAndFlush(any(RequirementMaster.class))).thenAnswer(invocation -> {
            RequirementMaster saved = invocation.getArgument(0);
            saved.setRequirementId(22L);
            return saved;
        });

        RequirementMasterVO response = requirementService.createRequirement(RequirementRequestVO.builder()
                .companyId(7L)
                .requirementName("Backend Support")
                .requirementCode("REQ-002")
                .minimumExperience(3)
                .numberOfResources(4)
                .openings(List.of(
                        RequirementOpeningRequestVO.builder()
                                .designation("Senior Engineer")
                                .skills(List.of(
                                        RequirementSkillRequestVO.builder().skillName("Java").build(),
                                        RequirementSkillRequestVO.builder().skillId(9L).build()))
                                .yearsOfExperience(3)
                                .requiredResourceCount(2)
                                .personResponsibleAgentId(7L)
                                .build(),
                        RequirementOpeningRequestVO.builder()
                                .designation("QA Engineer")
                                .skills(List.of(RequirementSkillRequestVO.builder()
                                        .skillName("Selenium").build()))
                                .yearsOfExperience(4)
                                .requiredResourceCount(2)
                                .personResponsibleAgentId(6L)
                                .build()))
                .build());

        assertEquals(2, response.getOpenings().size());
        assertEquals("Senior Engineer", response.getOpenings().get(0).getDesignation());
        assertEquals(7L, response.getOpenings().get(0).getPersonResponsibleAgentId());
        assertEquals(2, response.getOpenings().get(0).getSkills().size());
        assertEquals("Java", response.getOpenings().get(0).getSkills().get(0).getSkillName());
        assertEquals(9L, response.getOpenings().get(0).getSkills().get(1).getSkillId());
        assertEquals("Python", response.getOpenings().get(0).getSkills().get(1).getSkillName());
        assertEquals(4, response.getOpenings().get(1).getYearsOfExperience());
        assertEquals("Selenium", response.getOpenings().get(1).getSkills().get(0).getSkillName());
    }

    @Test
    void updatesRequirementAndPersistsOpeningSkills() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        RequirementMaster requirement = RequirementMaster.builder()
                .requirementId(21L)
                .company(company)
                .requirementName("Backend Support")
                .requirementCode("REQ20261")
                .minimumExperience(2)
                .numberOfResources(1)
                .openings(new java.util.ArrayList<>())
                .isActive(true)
                .build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(requirementMasterRepository.findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(21L, 7L))
                .thenReturn(Optional.of(requirement));
        when(requirementMasterRepository
                .existsByCompany_CompanyIdAndRequirementCodeAndRequirementIdNot(7L, "REQ20261", 21L))
                .thenReturn(false);
        when(skillMasterRepository.findBySkillNameAndCompany_CompanyIdAndIsActiveTrue("Java", 7L))
                .thenReturn(Optional.empty());
        when(requirementMasterRepository.saveAndFlush(any(RequirementMaster.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RequirementMasterVO response = requirementService.updateRequirement(RequirementRequestVO.builder()
                .requirementId(21L)
                .companyId(7L)
                .requirementName("Backend Support")
                .requirementCode("REQ20261")
                .minimumExperience(3)
                .numberOfResources(2)
                .openings(List.of(RequirementOpeningRequestVO.builder()
                        .designation("Senior Engineer")
                        .yearsOfExperience(3)
                        .requiredResourceCount(2)
                        .personResponsibleAgentId(7L)
                        .skills(List.of(RequirementSkillRequestVO.builder().skillName("Java").build()))
                        .build()))
                .build());

        assertEquals(1, response.getOpenings().size());
        assertEquals("Java", response.getOpenings().get(0).getSkills().get(0).getSkillName());
    }

    @Test
    void updatesRequirementWithoutReplacingOpeningsWhenOpeningsAreOmitted() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        RequirementMaster requirement = RequirementMaster.builder()
                .requirementId(21L)
                .company(company)
                .requirementName("Backend Support")
                .requirementCode("REQ20261")
                .minimumExperience(2)
                .numberOfResources(1)
                .isActive(true)
                .openings(new java.util.ArrayList<>())
                .build();
        RequirementOpeningSkillMapping skillMapping = RequirementOpeningSkillMapping.builder()
                .skillName("Java")
                .build();
        RequirementOpening opening = RequirementOpening.builder()
                .requirement(requirement)
                .designation("Senior Engineer")
                .yearsOfExperience(3)
                .requiredResourceCount(2)
                .openingSkills(new java.util.ArrayList<>(List.of(skillMapping)))
                .build();
        skillMapping.setOpening(opening);
        requirement.getOpenings().add(opening);

        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(requirementMasterRepository.findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(21L, 7L))
                .thenReturn(Optional.of(requirement));
        when(requirementMasterRepository
                .existsByCompany_CompanyIdAndRequirementCodeAndRequirementIdNot(7L, "REQ20261", 21L))
                .thenReturn(false);
        when(requirementMasterRepository.saveAndFlush(any(RequirementMaster.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RequirementMasterVO response = requirementService.updateRequirement(RequirementRequestVO.builder()
                .requirementId(21L)
                .companyId(7L)
                .requirementName("Backend Support Updated")
                .requirementCode("REQ20261")
                .minimumExperience(3)
                .numberOfResources(2)
                .build());

        assertEquals(1, response.getOpenings().size());
        assertEquals("Senior Engineer", response.getOpenings().get(0).getDesignation());
        assertEquals(1, response.getOpenings().get(0).getSkills().size());
        assertEquals("Java", response.getOpenings().get(0).getSkills().get(0).getSkillName());
    }

    @Test
    void assignsBpAgentToOrganizationUsingTheSameUserAndCentralizedAccessFlag() {
        CompanyMaster organization = CompanyMaster.builder().companyId(7L).isActive(true).build();
        CompanyMaster partnerCompany = CompanyMaster.builder().companyId(9L).isActive(true).build();
        RequirementMaster requirement = RequirementMaster.builder()
                .requirementId(21L)
                .company(organization)
                .createdBy(3L)
                .isCreatorAdmin(true)
                .build();
        User user = User.builder().userId(50L).build();
        AgentMaster bpAgent = AgentMaster.builder()
                .agentId(90L)
                .agentName("BP Agent")
                .mailId("sindhuela96@gmail.com")
                .accessId("BP-90")
                .user(user)
                .build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(organization));
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(9L)).thenReturn(Optional.of(partnerCompany));
        when(requirementMasterRepository.findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(21L, 7L))
                .thenReturn(Optional.of(requirement));
        when(businessPartnerRepository
                .findByCompany_CompanyIdAndRequirements_RequirementIdAndIsActiveTrueOrderByBusinessPartnerIdDesc(
                        7L, 21L))
                .thenReturn(List.of(BusinessPartner.builder().mappedCompany(partnerCompany).build()));
        when(agentMasterRepository
                .findFirstByMailIdIgnoreCaseAndOrganization_CompanyIdAndIsActiveTrueOrderByAgentIdAsc(
                        "sindhuela96@gmail.com", 9L))
                .thenReturn(Optional.of(bpAgent));
        when(agentMasterRepository.findByUser_UserIdAndOrganization_CompanyId(50L, 7L))
                .thenReturn(Optional.empty());
        when(agentMasterRepository
                .findFirstByMailIdIgnoreCaseAndOrganization_CompanyIdAndIsActiveTrueOrderByAgentIdAsc(
                        "sindhuela@dp.com", 7L))
                .thenReturn(Optional.empty());
        List<AgentMaster> savedAgents = new java.util.ArrayList<>();
        when(agentMasterRepository.saveAll(any())).thenAnswer(invocation -> {
            Iterable<AgentMaster> agents = invocation.getArgument(0);
            agents.forEach(savedAgents::add);
            return savedAgents;
        });
        when(commonMapper.toAgentMasterVO(any(AgentMaster.class))).thenAnswer(invocation -> {
            AgentMaster agent = invocation.getArgument(0);
            return AgentMasterVO.builder().agentId(100L)
                    .centralizedAccess(agent.getCentralizedAccess()).build();
        });

        List<AgentMasterVO> response = requirementService.assignManpower(ManpowerAssignmentRequestVO.builder()
                .requirementId(21L)
                .orgId(7L)
                .bpOrgId(9L)
                .agents(List.of(ManpowerAgentRequestVO.builder()
                        .bpAgentEmail("sindhuela96@gmail.com")
                        .companyEmail("sindhuela@dp.com")
                        .centralizedAccess(true)
                        .build()))
                .build());

        assertEquals(1, response.size());
        assertEquals(Boolean.TRUE, response.get(0).getCentralizedAccess());
        verify(agentMasterRepository).saveAll(any());
        AgentMaster created = savedAgents.get(0);
        assertEquals(7L, created.getOrganization().getCompanyId());
        assertEquals("sindhuela@dp.com", created.getMailId());
        assertEquals(user, created.getUser());
        assertEquals(Boolean.TRUE, created.getCentralizedAccess());
        assertEquals("BP-90", created.getAccessId());
        assertEquals(3L, created.getCreatedBy());
    }

    @Test
    void wrapsUnexpectedManpowerAssignmentErrorsAsDefaultServiceErrors() {
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L))
                .thenThrow(new IllegalStateException("database unavailable"));

        FlickzzDeskException exception = assertThrows(FlickzzDeskException.class,
                () -> requirementService.assignManpower(ManpowerAssignmentRequestVO.builder()
                        .requirementId(21L)
                        .orgId(7L)
                        .bpOrgId(9L)
                        .agents(List.of(ManpowerAgentRequestVO.builder()
                                .bpAgentEmail("agent@bp.com")
                                .companyEmail("agent@company.com")
                                .centralizedAccess(true)
                                .build()))
                        .build()));

        assertEquals(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE, exception.getErrorCode());
    }

    @Test
    void mapsExistingCompanySkillToOpening() {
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
        when(requirementMasterRepository.saveAndFlush(any(RequirementMaster.class))).thenAnswer(invocation -> {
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
                .openings(List.of(RequirementOpeningRequestVO.builder()
                        .designation("Engineer")
                        .yearsOfExperience(1)
                        .requiredResourceCount(1)
                        .skills(List.of(RequirementSkillRequestVO.builder()
                                .skillName("Java")
                                .build()))
                        .build()))
                .build());

        assertEquals(12L, response.getOpenings().get(0).getSkills().get(0).getSkillId());
        assertEquals("Java", response.getOpenings().get(0).getSkills().get(0).getSkillName());
    }

    @Test
    void createsRequirementWithMinimumExperienceAndNoMaximum() {
        CompanyMaster company = CompanyMaster.builder().companyId(7L).build();
        when(companyMasterRepository.findByCompanyIdAndIsActiveTrue(7L)).thenReturn(Optional.of(company));
        when(requirementMasterRepository.saveAndFlush(any(RequirementMaster.class))).thenAnswer(invocation -> {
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
        RequirementOpening opening = RequirementOpening.builder()
                .requirement(requirement)
                .designation("Engineer")
                .yearsOfExperience(2)
                .requiredResourceCount(1)
                .openingSkills(new java.util.ArrayList<>())
                .build();
        java.util.Arrays.stream(skillNames)
                .map(skillName -> RequirementOpeningSkillMapping.builder()
                        .opening(opening)
                        .skillName(skillName)
                        .build())
                .forEach(opening.getOpeningSkills()::add);
        requirement.setOpenings(List.of(opening));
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
