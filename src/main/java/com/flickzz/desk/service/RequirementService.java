package com.flickzz.desk.service;

import com.flickzz.desk.exception.FlickzzDeskErrorCodes;
import com.flickzz.desk.exception.FlickzzDeskException;
import com.flickzz.desk.mapper.CommonMapper;
import com.flickzz.desk.model.*;
import com.flickzz.desk.repo.*;
import com.flickzz.desk.vo.*;
import com.flickzz.desk.vo.request.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Year;
import java.util.*;

@Service
public class RequirementService {

    private static final Logger log = LoggerFactory.getLogger(RequirementService.class);
    private static final int REQUIREMENT_NAME_MAX_LENGTH = 25;

    private final RequirementMasterRepository requirementMasterRepository;
    private final CompanyMasterRepository companyMasterRepository;
    private final SkillMasterRepository skillMasterRepository;
    private final BusinessPartnerRepository businessPartnerRepository;
    private final AgentMasterRepository agentMasterRepository;
    private final AgentSkillsMappingRepository agentSkillsMappingRepository;
    private final CommonMapper commonMapper;

    public RequirementService(RequirementMasterRepository requirementMasterRepository,
                              CompanyMasterRepository companyMasterRepository,
                              SkillMasterRepository skillMasterRepository,
                              BusinessPartnerRepository businessPartnerRepository,
                              AgentMasterRepository agentMasterRepository,
                              AgentSkillsMappingRepository agentSkillsMappingRepository,
                              CommonMapper commonMapper) {
        this.requirementMasterRepository = requirementMasterRepository;
        this.companyMasterRepository = companyMasterRepository;
        this.skillMasterRepository = skillMasterRepository;
        this.businessPartnerRepository = businessPartnerRepository;
        this.agentMasterRepository = agentMasterRepository;
        this.agentSkillsMappingRepository = agentSkillsMappingRepository;
        this.commonMapper = commonMapper;
    }

    @Transactional
    public RequirementMasterVO createRequirement(RequirementRequestVO request) {
        try {
            validateRequest(request);
            CompanyMaster company = getActiveCompany(request.getCompanyId());
            validateCodeAvailable(company.getCompanyId(), request.getRequirementCode(), null);
            RequirementMaster requirement = RequirementMaster.builder()
                    .company(company)
                    .requirementName(request.getRequirementName().trim())
                    .requirementCode(request.getRequirementCode().trim())
                    .minimumExperience(request.getMinimumExperience())
                    .maximumExperience(request.getMaximumExperience())
                    .numberOfResources(request.getNumberOfResources())
                    .createdBy(request.getCreatedBy() == null ? 0L : request.getCreatedBy())
                    .isCreatorAdmin(Boolean.TRUE.equals(request.getIsCreatorAdmin()))
                    .isActive(true)
                    .openings(new ArrayList<>())
                    .build();

            applyOpenings(requirement, request.getOpenings(), company);
            RequirementMaster savedRequirement = requirementMasterRepository.saveAndFlush(requirement);
            return toVO(savedRequirement);
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (DataIntegrityViolationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in createRequirement method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private void validateRequest(RequirementRequestVO request) {
        if (request == null) {
            throw invalid("request");
        }
        if (request.getCompanyId() == null) {
            throw invalid("companyId");
        }
        if (!StringUtils.hasText(request.getRequirementName())
                || request.getRequirementName().trim().length() > REQUIREMENT_NAME_MAX_LENGTH) {
            throw invalid("requirementName (maximum 25 characters)");
        }
        if (!StringUtils.hasText(request.getRequirementCode())
                || request.getRequirementCode().trim().length() > 25) {
            throw invalid("requirementCode (maximum 25 characters)");
        }
        validateExperienceRange(request.getMinimumExperience(), request.getMaximumExperience(),
                "requirement experience");
        if (request.getNumberOfResources() == null || request.getNumberOfResources() < 1) {
            throw invalid("numberOfResources");
        }
        if (request.getOpenings() != null) {
            for (RequirementOpeningRequestVO opening : request.getOpenings()) {
                if (opening == null || !StringUtils.hasText(opening.getDesignation())
                        || opening.getDesignation().trim().length() > 100) {
                    throw invalid("opening designation (maximum 100 characters)");
                }
                if (opening.getYearsOfExperience() == null || opening.getYearsOfExperience() < 0) {
                    throw invalid("opening yearsOfExperience");
                }
                if (opening.getRequiredResourceCount() == null || opening.getRequiredResourceCount() < 1) {
                    throw invalid("opening requiredResourceCount");
                }
            }
        }
    }

    private void validateCodeAvailable(Long companyId, String requirementCode, Long requirementId) {
        boolean alreadyExists = requirementId == null
                ? requirementMasterRepository.existsByCompany_CompanyIdAndRequirementCode(
                companyId, requirementCode.trim())
                : requirementMasterRepository.existsByCompany_CompanyIdAndRequirementCodeAndRequirementIdNot(
                companyId, requirementCode.trim(), requirementId);
        if (alreadyExists) {
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.ALREADY_EXISTS,
                    "Requirement code " + requirementCode.trim() + " already exists for this company.");
        }
    }

    private void applyOpenings(RequirementMaster requirement, List<RequirementOpeningRequestVO> requestedOpenings,
                               CompanyMaster company) {
        if (requestedOpenings == null) {
            return;
        }
        requirement.getOpenings().clear();
        for (RequirementOpeningRequestVO requestedOpening : requestedOpenings) {
            RequirementOpening opening = RequirementOpening.builder()
                    .requirement(requirement)
                    .designation(requestedOpening.getDesignation().trim())
                    .yearsOfExperience(requestedOpening.getYearsOfExperience())
                    .requiredResourceCount(requestedOpening.getRequiredResourceCount())
                    .personResponsibleAgentId(requestedOpening.getPersonResponsibleAgentId())
                    .openingSkills(new ArrayList<>())
                    .build();
            applyOpeningSkills(opening, requestedOpening.getSkills(), company);
            requirement.getOpenings().add(opening);
        }
    }

    private void applyOpeningSkills(RequirementOpening opening, List<RequirementSkillRequestVO> requestedSkills,
                                    CompanyMaster company) {
        List<RequirementSkillRequestVO> skills = requestedSkills == null ? List.of() : requestedSkills;
        Set<String> seen = new HashSet<>();
        for (RequirementSkillRequestVO requestedSkill : skills) {
            if (requestedSkill == null) {
                throw invalid("opening skills");
            }
            ResolvedSkill resolved = resolveSkill(requestedSkill, company);
            if (!seen.add(resolved.key())) {
                throw invalid("duplicate opening skills");
            }
            opening.getOpeningSkills().add(RequirementOpeningSkillMapping.builder()
                    .opening(opening)
                    .skill(resolved.skill())
                    .skillName(resolved.skillName())
                    .build());
        }
    }

    private void validateExperienceRange(Integer minimum, Integer maximum, String field) {
        if (minimum == null || minimum < 0 || (maximum != null && maximum < minimum)) {
            throw invalid(field + " (minimum must be non-negative and maximum, when provided, must be at least minimum)");
        }
    }

    private ResolvedSkill resolveSkill(RequirementSkillRequestVO requestedSkill, CompanyMaster company) {
        if (requestedSkill.getSkillId() != null) {
            SkillMaster skill = skillMasterRepository
                    .findBySkillIdAndCompany_CompanyIdAndIsActiveTrue(
                            requestedSkill.getSkillId(), company.getCompanyId())
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Skill doesn't exist or is inactive for the requested company."));
            if (StringUtils.hasText(requestedSkill.getSkillName())
                    && !skill.getSkillName().equalsIgnoreCase(requestedSkill.getSkillName().trim())) {
                throw invalid("skillName does not match skillId");
            }
            return new ResolvedSkill(skillKey(skill, skill.getSkillName()), skill, skill.getSkillName());
        }
        if (!StringUtils.hasText(requestedSkill.getSkillName())) {
            throw invalid("skillName or skillId");
        }

        String skillName = requestedSkill.getSkillName().trim();
        if (skillName.length() > 100) {
            throw invalid("skillName (maximum 100 characters)");
        }
        SkillMaster existingSkill = skillMasterRepository
                .findBySkillNameAndCompany_CompanyIdAndIsActiveTrue(skillName, company.getCompanyId())
                .orElse(null);
        if (existingSkill != null) {
            return new ResolvedSkill(skillKey(existingSkill, existingSkill.getSkillName()), existingSkill,
                    existingSkill.getSkillName());
        }
        return new ResolvedSkill(skillKey(null, skillName), null, skillName);
    }

    private String skillKey(SkillMaster skill, String skillName) {
        return skill == null
                ? "name:" + skillName.toLowerCase(Locale.ROOT)
                : "id:" + skill.getSkillId();
    }

    @Transactional
    public RequirementMasterVO updateRequirement(RequirementRequestVO request) {
        try {
            validateRequest(request);
            if (request.getRequirementId() == null) {
                throw invalid("requirementId");
            }

            CompanyMaster company = getActiveCompany(request.getCompanyId());
            RequirementMaster requirement = requirementMasterRepository
                    .findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(
                            request.getRequirementId(), company.getCompanyId())
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Requirement doesn't exist for the requested company."));
            validateCodeAvailable(company.getCompanyId(), request.getRequirementCode(), requirement.getRequirementId());

            requirement.setRequirementName(request.getRequirementName().trim());
            requirement.setRequirementCode(request.getRequirementCode().trim());
            requirement.setMinimumExperience(request.getMinimumExperience());
            requirement.setMaximumExperience(request.getMaximumExperience());
            requirement.setNumberOfResources(request.getNumberOfResources());
            requirement.setUpdatedBy(request.getUpdatedBy());
            requirement.setIsUpdaterAdmin(Boolean.TRUE.equals(request.getIsUpdaterAdmin()));

            applyOpenings(requirement, request.getOpenings(), company);
            RequirementMaster savedRequirement = requirementMasterRepository.saveAndFlush(requirement);
            return toVO(savedRequirement);
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (DataIntegrityViolationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in updateRequirement method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    @Transactional
    public void deleteRequirement(Long companyId, Long requirementId, Long deletedBy) {
        try {
            CompanyMaster company = getActiveCompany(companyId);
            RequirementMaster requirement = requirementMasterRepository
                    .findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(requirementId, company.getCompanyId())
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Requirement doesn't exist for the requested company."));

            requirement.setIsActive(false);
            requirement.setUpdatedBy(deletedBy);
            requirementMasterRepository.save(requirement);
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (DataIntegrityViolationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in deleteRequirement method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private CompanyMaster getActiveCompany(Long companyId) {
        if (companyId == null) {
            throw invalid("companyId");
        }
        return companyMasterRepository.findByCompanyIdAndIsActiveTrue(companyId)
                .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                        "Company doesn't exist or is inactive."));
    }

    private FlickzzDeskException invalid(String field) {
        return new FlickzzDeskException(FlickzzDeskErrorCodes.INVALID_FIELD, field);
    }

    @Transactional
    public RequirementMasterVO changeRequirementStatus(RequirementStatusRequestVO request) {
        try {
            if (request == null || request.getRequirementId() == null || request.getRequirementId() <= 0
                    || request.getCompanyId() == null || request.getCompanyId() <= 0
                    || request.getIsActive() == null) {
                throw invalid("requirement status data");
            }

            CompanyMaster company = getActiveCompany(request.getCompanyId());
            RequirementMaster requirement = requirementMasterRepository
                    .findByRequirementIdAndCompany_CompanyId(request.getRequirementId(), company.getCompanyId())
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Requirement doesn't exist for the requested company."));

            requirement.setIsActive(request.getIsActive());
            requirement.setUpdatedBy(request.getUpdatedBy());
            requirement.setIsUpdaterAdmin(Boolean.TRUE.equals(request.getIsUpdaterAdmin()));
            return toVO(requirementMasterRepository.save(requirement));
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (DataIntegrityViolationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in changeRequirementStatus method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private RequirementMasterVO toVO(RequirementMaster requirement) {
        return RequirementMasterVO.builder()
                .requirementId(requirement.getRequirementId())
                .companyId(requirement.getCompany().getCompanyId())
                .requirementName(requirement.getRequirementName())
                .requirementCode(requirement.getRequirementCode())
                .minimumExperience(requirement.getMinimumExperience())
                .maximumExperience(requirement.getMaximumExperience())
                .numberOfResources(requirement.getNumberOfResources())
                .isActive(requirement.getIsActive())
                .openings(requirement.getOpenings().stream()
                        .map(opening -> RequirementOpeningVO.builder()
                                .openingId(opening.getOpeningId())
                                .designation(opening.getDesignation())
                                .yearsOfExperience(opening.getYearsOfExperience())
                                .requiredResourceCount(opening.getRequiredResourceCount())
                                .personResponsibleAgentId(opening.getPersonResponsibleAgentId())
                                .skills(opening.getOpeningSkills().stream()
                                        .map(mapping -> RequirementSkillVO.builder()
                                                .skillId(mapping.getSkill() == null
                                                        ? null : mapping.getSkill().getSkillId())
                                                .skillName(mapping.getSkillName())
                                                .build())
                                        .toList())
                                .build())
                        .toList())
                .build();
    }

    @Transactional(readOnly = true)
    public List<RequirementMasterVO> getRequirements(Long companyId, Boolean status) {
        try {
            getActiveCompany(companyId);
            if (status) {
                return requirementMasterRepository
                        .findAllByCompany_CompanyIdAndIsActiveTrueOrderByRequirementIdDesc(companyId)
                        .stream()
                        .map(this::toVO)
                        .toList();
            } else {
                return requirementMasterRepository.findAllByCompany_CompanyIdOrderByRequirementIdDesc(companyId).stream()
                        .map(this::toVO)
                        .toList();
            }
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in getRequirements method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    @Transactional(readOnly = true)
    public String getNextRequirementCode(Long orgId) {
        try {
            CompanyMaster company = getActiveCompany(orgId);
            String prefix = "REQ" + Year.now().getValue();
            long maxSequence = requirementMasterRepository
                    .findAllByCompany_CompanyIdAndRequirementCodeStartingWith(company.getCompanyId(), prefix)
                    .stream()
                    .map(RequirementMaster::getRequirementCode)
                    .filter(code -> code.startsWith(prefix))
                    .map(code -> code.substring(prefix.length()))
                    .filter(sequence -> sequence.matches("\\d+"))
                    .mapToLong(Long::parseLong)
                    .max()
                    .orElse(0L);
            return prefix + Math.addExact(maxSequence, 1L);
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in getNextRequirementCode method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    @Transactional(readOnly = true)
    public List<BusinessPartnerCompanyVO> getBusinessPartnerCompany(RequirementBusinessPartnerRequestVO request) {
        try {
            if (request == null || request.getRequirementId() == null || request.getRequirementId() <= 0
                    || request.getOrgId() == null || request.getOrgId() <= 0) {
                throw invalid("requirementId and orgId");
            }

            CompanyMaster organization = getActiveCompany(request.getOrgId());
            requirementMasterRepository
                    .findByRequirementIdAndCompany_CompanyId(request.getRequirementId(), organization.getCompanyId())
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Requirement doesn't exist for the requested organization."));

            List<BusinessPartner> businessPartner = businessPartnerRepository
                    .findByCompany_CompanyIdAndRequirements_RequirementIdAndIsActiveTrueOrderByBusinessPartnerIdDesc(
                            organization.getCompanyId(), request.getRequirementId());

            return businessPartner.stream()
                    .map(assignment -> BusinessPartnerCompanyVO.builder()
                            .companyId(assignment.getMappedCompany().getCompanyId())
                            .companyName(assignment.getMappedCompany().getCompanyName())
                            .refNo(assignment.getRefNo())
                            .build())
                    .toList();
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in getBusinessPartnerCompany method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    @Transactional(readOnly = true)
    public List<AgentRequirementValidationVO> validateAgentForRequirement(AgentRequirementValidationRequestVO request) {
        try {
            if (request == null || request.getRequirementId() == null || request.getRequirementId() <= 0
                    || request.getOrgId() == null || request.getOrgId() <= 0
                    || request.getBpOrgId() == null || request.getBpOrgId() <= 0
                    || request.getBpAgentEmails() == null || request.getBpAgentEmails().isEmpty()
                    || request.getBpAgentEmails().stream().anyMatch(email -> !StringUtils.hasText(email))) {
                throw invalid("requirementId, orgId, bpOrgId and bpAgentEmails");
            }

            CompanyMaster organization = getActiveCompany(request.getOrgId());
            getActiveCompany(request.getBpOrgId());
            RequirementMaster requirement = requirementMasterRepository
                    .findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(
                            request.getRequirementId(), organization.getCompanyId())
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Requirement doesn't exist or is inactive for the requested organization."));

            boolean partnerAssigned = businessPartnerRepository
                    .findByCompany_CompanyIdAndRequirements_RequirementIdAndIsActiveTrueOrderByBusinessPartnerIdDesc(
                            organization.getCompanyId(), requirement.getRequirementId())
                    .stream()
                    .anyMatch(partner -> partner.getMappedCompany().getCompanyId().equals(request.getBpOrgId()));
            if (!partnerAssigned) {
                throw new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                        "Business partner isn't assigned to the requested requirement.");
            }

            return request.getBpAgentEmails().stream()
                    .map(email -> validateAgent(requirement, email.trim(), request.getBpOrgId()))
                    .toList();
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in validateAgentForRequirement method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private AgentRequirementValidationVO validateAgent(RequirementMaster requirement, String email,
                                                       Long bpOrgId) {
        AgentMaster agent = agentMasterRepository
                .findFirstByMailIdIgnoreCaseAndOrganization_CompanyIdAndIsActiveTrueOrderByAgentIdAsc(email, bpOrgId)
                .orElse(null);
        if (agent == null) {
            return AgentRequirementValidationVO.builder()
                    .bpAgentEmail(email)
                    .matches(false)
                    .build();
        }

        List<AgentSkillsMapping> agentSkills = agentSkillsMappingRepository
                .findByAgentAgentIdAndIsActiveTrue(agent.getAgentId());

        Map<String, String> requiredSkillNames = new LinkedHashMap<>();
        requirement.getOpenings().stream()
                .flatMap(opening -> opening.getOpeningSkills().stream())
                .map(RequirementOpeningSkillMapping::getSkillName)
                .forEach(skillName -> requiredSkillNames.putIfAbsent(
                        skillName.toLowerCase(Locale.ROOT), skillName));

        List<AgentRequirementSkillMatchVO> skillMatches = requiredSkillNames.values().stream()
                .map(requiredSkillName -> {
                    AgentSkillsMapping agentSkill = agentSkills.stream()
                            .filter(mapping -> Boolean.TRUE.equals(mapping.getSkill().getIsActive()))
                            .filter(mapping -> mapping.getSkill().getSkillName()
                                    .equalsIgnoreCase(requiredSkillName.trim()))
                            .findFirst()
                            .orElse(null);
                    if (agentSkill == null) {
                        return AgentRequirementSkillMatchVO.builder()
                                .skillName(requiredSkillName)
                                .skillMatched(false)
                                .experienceMatched(false)
                                .build();
                    }

                    boolean experienceMatched = isExperienceInRange(agentSkill,
                            requirement.getMinimumExperience(), requirement.getMaximumExperience());
                    return AgentRequirementSkillMatchVO.builder()
                            .skillName(requiredSkillName)
                            .skillMatched(true)
                            .experienceMatched(experienceMatched)
                            .experienceYears(agentSkill.getExperienceYears())
                            .experienceMonths(agentSkill.getExperienceMonths())
                            .build();
                })
                .toList();

        boolean matches = !skillMatches.isEmpty()
                && skillMatches.stream().allMatch(skill -> skill.isSkillMatched() && skill.isExperienceMatched());
        return AgentRequirementValidationVO.builder()
                .requirementId(requirement.getRequirementId())
                .bpAgentEmail(agent.getMailId())
                .matches(matches)
                .minimumExperience(requirement.getMinimumExperience())
                .maximumExperience(requirement.getMaximumExperience())
                .skills(skillMatches)
                .build();
    }

    private boolean isExperienceInRange(AgentSkillsMapping agentSkill, Integer minimumExperience,
                                        Integer maximumExperience) {
        long experienceMonths = agentSkill.getExperienceYears() * 12L + agentSkill.getExperienceMonths();
        return experienceMonths >= minimumExperience * 12L
                && (maximumExperience == null || experienceMonths <= maximumExperience * 12L);
    }

    @Transactional
    public List<AgentMasterVO> assignManpower(ManpowerAssignmentRequestVO request) {
        try {
            if (request == null || request.getRequirementId() == null || request.getRequirementId() <= 0
                    || request.getOrgId() == null || request.getOrgId() <= 0
                    || request.getBpOrgId() == null || request.getBpOrgId() <= 0
                    || request.getAgents() == null || request.getAgents().isEmpty()
                    || request.getAgents().stream().anyMatch(agent -> agent == null
                    || !StringUtils.hasText(agent.getBpAgentEmail())
                    || !StringUtils.hasText(agent.getCompanyEmail())
                    || agent.getCentralizedAccess() == null)) {
                throw invalid("requirementId, orgId, bpOrgId and agents (bpAgentEmail, companyEmail, centralizedAccess)");
            }

            CompanyMaster organization = getActiveCompany(request.getOrgId());
            getActiveCompany(request.getBpOrgId());
            RequirementMaster requirement = requirementMasterRepository
                    .findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(
                            request.getRequirementId(), organization.getCompanyId())
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Requirement doesn't exist or is inactive for the requested organization."));

            boolean partnerAssigned = businessPartnerRepository
                    .findByCompany_CompanyIdAndRequirements_RequirementIdAndIsActiveTrueOrderByBusinessPartnerIdDesc(
                            organization.getCompanyId(), requirement.getRequirementId())
                    .stream()
                    .anyMatch(partner -> partner.getMappedCompany().getCompanyId().equals(request.getBpOrgId()));
            if (!partnerAssigned) {
                throw new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                        "Business partner isn't assigned to the requested requirement.");
            }

            Set<String> bpEmails = new HashSet<>();
            Set<String> companyEmails = new HashSet<>();
            Set<Long> userIds = new HashSet<>();
            List<AgentMaster> assignments = new ArrayList<>();
            for (ManpowerAgentRequestVO requestedAgent : request.getAgents()) {
                String bpEmail = requestedAgent.getBpAgentEmail().trim();
                String companyEmail = requestedAgent.getCompanyEmail().trim();
                if (!bpEmails.add(bpEmail.toLowerCase(Locale.ROOT))
                        || !companyEmails.add(companyEmail.toLowerCase(Locale.ROOT))) {
                    throw invalid("agents (duplicate bpAgentEmail or companyEmail)");
                }

                AgentMaster bpAgent = agentMasterRepository
                        .findFirstByMailIdIgnoreCaseAndOrganization_CompanyIdAndIsActiveTrueOrderByAgentIdAsc(
                                bpEmail, request.getBpOrgId())
                        .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                                "Business partner agent " + bpEmail + " doesn't exist or is inactive."));
                User user = bpAgent.getUser();
                if (user == null || user.getUserId() == null) {
                    throw new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Business partner agent " + bpEmail + " isn't linked to a user.");
                }
                if (!userIds.add(user.getUserId())) {
                    throw invalid("agents (multiple emails resolve to the same user)");
                }
                if (agentMasterRepository
                        .findFirstByMailIdIgnoreCaseAndOrganization_CompanyIdAndIsActiveTrueOrderByAgentIdAsc(
                                companyEmail, organization.getCompanyId())
                        .isPresent()) {
                    throw new FlickzzDeskException(FlickzzDeskErrorCodes.ALREADY_EXISTS,
                            "Agent email already exists for the requested organization: " + companyEmail);
                }
                if (agentMasterRepository.findByUser_UserIdAndOrganization_CompanyId(
                        user.getUserId(), organization.getCompanyId()).isPresent()) {
                    throw new FlickzzDeskException(FlickzzDeskErrorCodes.ALREADY_EXISTS,
                            "Agent already exists for the requested organization: " + companyEmail);
                }

                assignments.add(AgentMaster.builder()
                        .agentName(bpAgent.getAgentName())
                        .mailId(companyEmail)
                        .accessId(bpAgent.getAccessId())
                        .user(user)
                        .organization(organization)
                        .centralizedAccess(requestedAgent.getCentralizedAccess())
                        .createdBy(requirement.getCreatedBy())
                        .isCreatorAdmin(requirement.getIsCreatorAdmin())
                        .build());
            }

            return agentMasterRepository.saveAll(assignments).stream()
                    .map(commonMapper::toAgentMasterVO)
                    .toList();
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (DataIntegrityViolationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error assigning manpower to requirement {}",
                    request == null ? null : request.getRequirementId(), e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private record ResolvedSkill(String key, SkillMaster skill, String skillName) {
    }
}
