package com.flickzz.desk.service;

import com.flickzz.desk.exception.FlickzzDeskErrorCodes;
import com.flickzz.desk.exception.FlickzzDeskException;
import com.flickzz.desk.model.*;
import com.flickzz.desk.repo.AgentMasterRepository;
import com.flickzz.desk.repo.AgentSkillsMappingRepository;
import com.flickzz.desk.repo.BusinessPartnerRepository;
import com.flickzz.desk.repo.CompanyMasterRepository;
import com.flickzz.desk.repo.RequirementMasterRepository;
import com.flickzz.desk.repo.SkillMasterRepository;
import com.flickzz.desk.vo.AgentRequirementSkillMatchVO;
import com.flickzz.desk.vo.AgentRequirementValidationVO;
import com.flickzz.desk.vo.BusinessPartnerCompanyVO;
import com.flickzz.desk.vo.RequirementMasterVO;
import com.flickzz.desk.vo.RequirementSkillVO;
import com.flickzz.desk.vo.request.AgentRequirementValidationRequestVO;
import com.flickzz.desk.vo.request.RequirementBusinessPartnerRequestVO;
import com.flickzz.desk.vo.request.RequirementRequestVO;
import com.flickzz.desk.vo.request.RequirementSkillRequestVO;
import com.flickzz.desk.vo.request.RequirementStatusRequestVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Year;
import java.util.*;

@Service
public class RequirementService {

    private static final int REQUIREMENT_NAME_MAX_LENGTH = 25;

    private final RequirementMasterRepository requirementMasterRepository;
    private final CompanyMasterRepository companyMasterRepository;
    private final SkillMasterRepository skillMasterRepository;
    private final BusinessPartnerRepository businessPartnerRepository;
    private final AgentMasterRepository agentMasterRepository;
    private final AgentSkillsMappingRepository agentSkillsMappingRepository;

    public RequirementService(RequirementMasterRepository requirementMasterRepository,
                              CompanyMasterRepository companyMasterRepository,
                              SkillMasterRepository skillMasterRepository,
                              BusinessPartnerRepository businessPartnerRepository,
                              AgentMasterRepository agentMasterRepository,
                              AgentSkillsMappingRepository agentSkillsMappingRepository) {
        this.requirementMasterRepository = requirementMasterRepository;
        this.companyMasterRepository = companyMasterRepository;
        this.skillMasterRepository = skillMasterRepository;
        this.businessPartnerRepository = businessPartnerRepository;
        this.agentMasterRepository = agentMasterRepository;
        this.agentSkillsMappingRepository = agentSkillsMappingRepository;
    }

    @Transactional
    public RequirementMasterVO createRequirement(RequirementRequestVO request) {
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
                .requirementSkills(new ArrayList<>())
                .build();

        applySkills(requirement, request.getSkills(), company);
        return toVO(requirementMasterRepository.save(requirement));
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
    }

    private CompanyMaster getActiveCompany(Long companyId) {
        if (companyId == null) {
            throw invalid("companyId");
        }
        return companyMasterRepository.findByCompanyIdAndIsActiveTrue(companyId)
                .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                        "Company doesn't exist or is inactive."));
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

    private void applySkills(RequirementMaster requirement, List<RequirementSkillRequestVO> requestedSkills,
                             CompanyMaster company) {
        List<RequirementSkillRequestVO> skills = requestedSkills == null ? List.of() : requestedSkills;
        Map<String, ResolvedSkill> resolvedSkills = new LinkedHashMap<>();

        for (RequirementSkillRequestVO requestedSkill : skills) {
            if (requestedSkill == null) {
                throw invalid("skills");
            }
            ResolvedSkill resolved = resolveSkill(requestedSkill, company);
            if (resolvedSkills.putIfAbsent(resolved.key(), resolved) != null) {
                throw invalid("duplicate skills");
            }
        }

        Map<String, RequirementSkillMapping> currentMappings = new HashMap<>();
        for (RequirementSkillMapping mapping : requirement.getRequirementSkills()) {
            currentMappings.put(skillKey(mapping.getSkill(), mapping.getSkillName()), mapping);
        }
        requirement.getRequirementSkills().removeIf(
                mapping -> !resolvedSkills.containsKey(skillKey(mapping.getSkill(), mapping.getSkillName())));

        for (ResolvedSkill resolved : resolvedSkills.values()) {
            RequirementSkillMapping mapping = currentMappings.get(resolved.key());
            if (mapping == null || !requirement.getRequirementSkills().contains(mapping)) {
                mapping = RequirementSkillMapping.builder()
                        .requirement(requirement)
                        .skill(resolved.skill())
                        .skillName(resolved.skillName())
                        .build();
                requirement.getRequirementSkills().add(mapping);
            }
            mapping.setSkill(resolved.skill());
            mapping.setSkillName(resolved.skillName());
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
                .skills(requirement.getRequirementSkills().stream()
                        .map(mapping -> RequirementSkillVO.builder()
                                .skillId(mapping.getSkill() == null ? null : mapping.getSkill().getSkillId())
                                .skillName(mapping.getSkillName())
                                .build())
                        .toList())
                .build();
    }

    private FlickzzDeskException invalid(String field) {
        return new FlickzzDeskException(FlickzzDeskErrorCodes.INVALID_FIELD, field);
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

        applySkills(requirement, request.getSkills(), company);
        return toVO(requirementMasterRepository.save(requirement));
    }

    @Transactional
    public void deleteRequirement(Long companyId, Long requirementId, Long deletedBy) {
        CompanyMaster company = getActiveCompany(companyId);
        RequirementMaster requirement = requirementMasterRepository
                .findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(requirementId, company.getCompanyId())
                .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                        "Requirement doesn't exist for the requested company."));

        requirement.setIsActive(false);
        requirement.setUpdatedBy(deletedBy);
        requirementMasterRepository.save(requirement);
    }

    @Transactional
    public RequirementMasterVO changeRequirementStatus(RequirementStatusRequestVO request) {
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
    }

    @Transactional(readOnly = true)
    public List<RequirementMasterVO> getRequirements(Long companyId, Boolean status) {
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
    }

    @Transactional(readOnly = true)
    public String getNextRequirementCode(Long orgId) {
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
    }

    @Transactional(readOnly = true)
    public List<BusinessPartnerCompanyVO> getBusinessPartnerCompany(RequirementBusinessPartnerRequestVO request) {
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
    }

    @Transactional(readOnly = true)
    public List<AgentRequirementValidationVO> validateAgentForRequirement(AgentRequirementValidationRequestVO request) {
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

        List<AgentRequirementSkillMatchVO> skillMatches = requirement.getRequirementSkills().stream()
                .map(requiredSkill -> {
                    String requiredSkillName = requiredSkill.getSkillName();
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

    private record ResolvedSkill(String key, SkillMaster skill, String skillName) {
    }
}
