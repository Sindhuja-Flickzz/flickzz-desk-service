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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Year;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RequirementService {

    private static final Logger log = LoggerFactory.getLogger(RequirementService.class);
    private static final int REQUIREMENT_NAME_MAX_LENGTH = 25;

    private final RequirementMasterRepository requirementMasterRepository;
    private final RequirementResourceProposalRepository requirementResourceProposalRepository;
    private final CompanyMasterRepository companyMasterRepository;
    private final SkillMasterRepository skillMasterRepository;
    private final BusinessPartnerRepository businessPartnerRepository;
    private final AgentMasterRepository agentMasterRepository;
    private final AgentSkillsMappingRepository agentSkillsMappingRepository;
    private final CommonMapper commonMapper;
    private final CommonService commonService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public RequirementService(RequirementMasterRepository requirementMasterRepository,
                              RequirementResourceProposalRepository requirementResourceProposalRepository,
                              CompanyMasterRepository companyMasterRepository,
                              SkillMasterRepository skillMasterRepository,
                              BusinessPartnerRepository businessPartnerRepository,
                              AgentMasterRepository agentMasterRepository,
                              AgentSkillsMappingRepository agentSkillsMappingRepository,
                              CommonMapper commonMapper,
                              CommonService commonService,
                              AuditService auditService,
                              ObjectMapper objectMapper) {
        this.requirementMasterRepository = requirementMasterRepository;
        this.requirementResourceProposalRepository = requirementResourceProposalRepository;
        this.companyMasterRepository = companyMasterRepository;
        this.skillMasterRepository = skillMasterRepository;
        this.businessPartnerRepository = businessPartnerRepository;
        this.agentMasterRepository = agentMasterRepository;
        this.agentSkillsMappingRepository = agentSkillsMappingRepository;
        this.commonMapper = commonMapper;
        this.commonService = commonService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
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
            RequirementMasterVO response = toVO(savedRequirement);
            recordRequirementAudit("CREATE", savedRequirement.getRequirementId(),
                    serializeAuditValue(response), null, null, request.getCreatedBy(), company.getCompanyId());
            return response;
        } catch (FlickzzDeskException e) {
            recordRequirementException(e, "CREATE",
                    request == null ? null : request.getRequirementId(),
                    request == null ? null : request.getCreatedBy(),
                    request == null ? null : request.getCompanyId());
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            recordRequirementException(e, "CREATE",
                    request == null ? null : request.getRequirementId(),
                    request == null ? null : request.getCreatedBy(),
                    request == null ? null : request.getCompanyId());
            throw e;
        } catch (Exception e) {
            log.error("Exception in createRequirement method in RequirementService", e);
            recordRequirementException(e, "CREATE",
                    request == null ? null : request.getRequirementId(),
                    request == null ? null : request.getCreatedBy(),
                    request == null ? null : request.getCompanyId());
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

    private RequirementMasterVO toVO(RequirementMaster requirement) {
        return RequirementMasterVO.builder()
                .requirementId(requirement.getRequirementId())
                .companyId(requirement.getCompany().getCompanyId())
                .companyName(requirement.getCompany().getCompanyName())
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

    private void recordRequirementAudit(String action, Long requirementId, String newValue, String oldValue,
                                        String changedFields, Long userId, Long companyId) {
        auditService.recordAudit(commonMapper.toSystemAuditRequest(
                "Requirement", "Requirement", "RequirementMaster", requirementId, action,
                newValue, oldValue, changedFields, userId, "SYSTEM", companyId, "SUCCESS", null));
    }

    private String serializeAuditValue(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            log.error("Unable to serialize requirement audit snapshot", e);
            throw new IllegalStateException("Unable to serialize requirement audit snapshot", e);
        }
    }

    private void recordRequirementException(Exception exception, String action, Long requirementId,
                                            Long userId, Long companyId) {
        auditService.recordExceptionAudit(commonMapper.toSystemAuditRequest(
                "Requirement", "Requirement", "RequirementMaster", requirementId, action,
                null, null, null, userId, "SYSTEM", companyId, "FAILED", exception.getMessage()), exception);
    }

    private FlickzzDeskException invalid(String field) {
        return new FlickzzDeskException(FlickzzDeskErrorCodes.INVALID_FIELD, field);
    }

    private void validateExperienceRange(Integer minimum, Integer maximum, String field) {
        if (minimum == null || minimum < 0 || (maximum != null && maximum < minimum)) {
            throw invalid(field + " (minimum must be non-negative and maximum, when provided, must be at least minimum)");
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
            String oldValue = serializeAuditValue(toVO(requirement));

            requirement.setRequirementName(request.getRequirementName().trim());
            requirement.setRequirementCode(request.getRequirementCode().trim());
            requirement.setMinimumExperience(request.getMinimumExperience());
            requirement.setMaximumExperience(request.getMaximumExperience());
            requirement.setNumberOfResources(request.getNumberOfResources());
            requirement.setUpdatedBy(request.getUpdatedBy());
            requirement.setIsUpdaterAdmin(Boolean.TRUE.equals(request.getIsUpdaterAdmin()));

            applyOpenings(requirement, request.getOpenings(), company);
            RequirementMaster savedRequirement = requirementMasterRepository.saveAndFlush(requirement);
            RequirementMasterVO response = toVO(savedRequirement);
            recordRequirementAudit("UPDATE", savedRequirement.getRequirementId(),
                    serializeAuditValue(response), oldValue,
                    "[\"requirementName\",\"requirementCode\",\"minimumExperience\",\"maximumExperience\","
                            + "\"numberOfResources\",\"openings\",\"updatedBy\",\"isUpdaterAdmin\"]",
                    request.getUpdatedBy(), company.getCompanyId());
            return response;
        } catch (FlickzzDeskException e) {
            recordRequirementException(e, "UPDATE",
                    request == null ? null : request.getRequirementId(),
                    request == null ? null : request.getUpdatedBy(),
                    request == null ? null : request.getCompanyId());
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            recordRequirementException(e, "UPDATE",
                    request == null ? null : request.getRequirementId(),
                    request == null ? null : request.getUpdatedBy(),
                    request == null ? null : request.getCompanyId());
            throw e;
        } catch (Exception e) {
            log.error("Exception in updateRequirement method in RequirementService", e);
            recordRequirementException(e, "UPDATE",
                    request == null ? null : request.getRequirementId(),
                    request == null ? null : request.getUpdatedBy(),
                    request == null ? null : request.getCompanyId());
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

            String oldValue = serializeAuditValue(toVO(requirement));
            requirement.setIsActive(false);
            requirement.setUpdatedBy(deletedBy);
            RequirementMaster saved = requirementMasterRepository.save(requirement);
            recordRequirementAudit("DELETE", saved.getRequirementId(),
                    serializeAuditValue(toVO(saved)), oldValue, "[\"isActive\",\"updatedBy\"]",
                    deletedBy, company.getCompanyId());
        } catch (FlickzzDeskException e) {
            recordRequirementException(e, "DELETE", requirementId, deletedBy, companyId);
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            recordRequirementException(e, "DELETE", requirementId, deletedBy, companyId);
            throw e;
        } catch (Exception e) {
            log.error("Exception in deleteRequirement method in RequirementService", e);
            recordRequirementException(e, "DELETE", requirementId, deletedBy, companyId);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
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

            String oldValue = serializeAuditValue(toVO(requirement));
            requirement.setIsActive(request.getIsActive());
            requirement.setUpdatedBy(request.getUpdatedBy());
            requirement.setIsUpdaterAdmin(Boolean.TRUE.equals(request.getIsUpdaterAdmin()));
            RequirementMaster saved = requirementMasterRepository.save(requirement);
            RequirementMasterVO response = toVO(saved);
            recordRequirementAudit("UPDATE_STATUS", saved.getRequirementId(),
                    serializeAuditValue(response), oldValue,
                    "[\"isActive\",\"updatedBy\",\"isUpdaterAdmin\"]",
                    request.getUpdatedBy(), company.getCompanyId());
            return response;
        } catch (FlickzzDeskException e) {
            recordRequirementException(e, "UPDATE_STATUS",
                    request == null ? null : request.getRequirementId(),
                    request == null ? null : request.getUpdatedBy(),
                    request == null ? null : request.getCompanyId());
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            recordRequirementException(e, "UPDATE_STATUS",
                    request == null ? null : request.getRequirementId(),
                    request == null ? null : request.getUpdatedBy(),
                    request == null ? null : request.getCompanyId());
            throw e;
        } catch (Exception e) {
            log.error("Exception in changeRequirementStatus method in RequirementService", e);
            recordRequirementException(e, "UPDATE_STATUS",
                    request == null ? null : request.getRequirementId(),
                    request == null ? null : request.getUpdatedBy(),
                    request == null ? null : request.getCompanyId());
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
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
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getRequirements method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    @Transactional(readOnly = true)
    public List<RequirementMasterVO> getBpRequirements(Long orgId) {
        try {
            if (orgId == null || orgId <= 0) {
                throw invalid("orgId");
            }

            getActiveCompany(orgId);
            return requirementMasterRepository.findAllByActiveBP(orgId)
                    .stream()
                    .map(this::toVO)
                    .toList();
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getRequirementsFromActiveBusinessPartners method in RequirementService", e);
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
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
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
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getBusinessPartnerCompany method in RequirementService", e);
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

        List<AgentRequirementSkillMatchVO> skillMatches = matchAgentSkills(
                new ArrayList<>(requiredSkillNames.values()), agentSkills,
                requirement.getMinimumExperience(), requirement.getMaximumExperience());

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

    private List<AgentRequirementSkillMatchVO> matchAgentSkills(List<String> requiredSkillNames,
                                                                List<AgentSkillsMapping> agentSkills,
                                                                Integer minimumExperience,
                                                                Integer maximumExperience) {
        return requiredSkillNames.stream()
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
                            minimumExperience, maximumExperience);
                    return AgentRequirementSkillMatchVO.builder()
                            .skillName(requiredSkillName)
                            .skillMatched(true)
                            .experienceMatched(experienceMatched)
                            .experienceYears(agentSkill.getExperienceYears())
                            .experienceMonths(agentSkill.getExperienceMonths())
                            .build();
                })
                .toList();
    }

    private boolean isExperienceInRange(AgentSkillsMapping agentSkill, Integer minimumExperience,
                                        Integer maximumExperience) {
        long experienceMonths = agentSkill.getExperienceYears() * 12L + agentSkill.getExperienceMonths();
        return experienceMonths >= minimumExperience * 12L
                && (maximumExperience == null || experienceMonths <= maximumExperience * 12L);
    }

    @Transactional
    public List<OpeningAgentsValidationVO> proposeAgentsForOpenings(AgentOpeningsValidationRequestVO request) {
        try {
            List<OpeningAgentsValidationVO> validationResults = validateAgentsForOpenings(request);
            RequirementMaster requirement = requirementMasterRepository
                    .findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(
                            request.getRequirementId(), request.getRequirementOrgId())
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Requirement doesn't exist or is inactive for the requested organization."));

            List<RequirementResourceProposal> proposals = validationResults.stream()
                    .flatMap(opening -> opening.getAgents().stream()
                            .map(agent -> RequirementResourceProposal.builder()
                                    .requirement(requirement)
                                    .openingId(opening.getOpeningId())
                                    .requirementOrgId(request.getRequirementOrgId())
                                    .partnerOrgId(request.getPartnerOrgId())
                                    .partnerAgentId(agent.getAgentId())
                                    .matches(agent.isMatches())
                                    .proposalDetails(serializeAuditValue(agent))
                                    .isActive(true)
                                    .createdBy(request.getCreatedBy() == null ? 0L : request.getCreatedBy())
                                    .updatedBy(null)
                                    .isCreatorAdmin(Boolean.TRUE.equals(request.getIsCreatedByAdmin()))
                                    .isUpdaterAdmin(false)
                                    .build()))
                    .toList();
            requirementResourceProposalRepository.saveAllAndFlush(proposals);

            long matchedCount = proposals.stream()
                    .filter(proposal -> Boolean.TRUE.equals(proposal.getMatches()))
                    .count();
            recordRequirementAudit("PROPOSE_OPENINGS", requirement.getRequirementId(),
                    serializeAuditValue(Map.of("proposalCount", proposals.size(), "matchedAgentCount", matchedCount)),
                    null, null, request.getCreatedBy(), request.getRequirementOrgId());
            return validationResults;
        } catch (FlickzzDeskException e) {
            recordRequirementException(e, "PROPOSE_OPENINGS",
                    request == null ? null : request.getRequirementId(), request.getCreatedBy(),
                    request == null ? null : request.getRequirementOrgId());
            throw e;
        } catch (DataIntegrityViolationException e) {
            recordRequirementException(e, "PROPOSE_OPENINGS",
                    request == null ? null : request.getRequirementId(), request.getCreatedBy(),
                    request == null ? null : request.getRequirementOrgId());
            throw e;
        } catch (Exception e) {
            log.error("Exception in proposeAgentsForOpenings method in RequirementService", e);
            recordRequirementException(e, "PROPOSE_OPENINGS",
                    request == null ? null : request.getRequirementId(), request.getCreatedBy(),
                    request == null ? null : request.getRequirementOrgId());
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    @Transactional
    public List<OpeningAgentsValidationVO> validateAgentsForOpenings(AgentOpeningsValidationRequestVO request) {
        try {
            if (request == null || request.getRequirementId() == null || request.getRequirementId() <= 0
                    || request.getRequirementOrgId() == null || request.getRequirementOrgId() <= 0
                    || request.getPartnerOrgId() == null || request.getPartnerOrgId() <= 0
                    || request.getOpenings() == null || request.getOpenings().isEmpty()
                    || request.getOpenings().stream().anyMatch(opening -> opening == null
                    || opening.getOpeningId() == null || opening.getOpeningId() <= 0
                    || !StringUtils.hasText(opening.getDesignation())
                    || opening.getSkills() == null || opening.getSkills().isEmpty()
                    || opening.getSkills().stream().anyMatch(skill -> skill == null
                    || !StringUtils.hasText(skill.getSkillName()))
                    || opening.getYearsOfExperience() == null || opening.getYearsOfExperience() < 0
                    || opening.getRequiredResourceCount() == null || opening.getRequiredResourceCount() < 1
                    || opening.getAgentIds() == null || opening.getAgentIds().isEmpty()
                    || opening.getAgentIds().stream().anyMatch(agentId -> agentId == null || agentId <= 0))) {
                throw invalid("requirementId, orgId, companyId and valid openings");
            }

            getActiveCompany(request.getRequirementOrgId());
            getActiveCompany(request.getPartnerOrgId());
            RequirementMaster requirement = requirementMasterRepository
                    .findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(
                            request.getRequirementId(), request.getRequirementOrgId())
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Requirement doesn't exist or is inactive for the requested organization."));

            Set<Long> requirementOpeningIds = requirement.getOpenings().stream()
                    .map(RequirementOpening::getOpeningId)
                    .collect(Collectors.toSet());
            if (request.getOpenings().stream()
                    .anyMatch(opening -> !requirementOpeningIds.contains(opening.getOpeningId()))) {
                throw new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                        "An opening doesn't belong to the requested requirement.");
            }

            List<OpeningAgentsValidationVO> response = request.getOpenings().stream()
                    .map(opening -> OpeningAgentsValidationVO.builder()
                            .openingId(opening.getOpeningId())
                            .designation(opening.getDesignation())
                            .requiredResourceCount(opening.getRequiredResourceCount())
                            .agents(opening.getAgentIds().stream()
                                    .map(agentId -> validateAgentForOpening(
                                            agentId, request.getPartnerOrgId(), opening))
                                    .toList())
                            .build())
                    .toList();
            long matchedCount = response.stream()
                    .flatMap(opening -> opening.getAgents().stream())
                    .filter(AgentOpeningValidationVO::isMatches)
                    .count();
            return response;
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in validateAgentsForOpenings method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private AgentOpeningValidationVO validateAgentForOpening(Long agentId, Long companyId,
                                                             OpeningAgentValidationRequestVO opening) {
        AgentMaster agent = agentMasterRepository.findById(agentId)
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIsActive())
                        && candidate.getOrganization() != null
                        && companyId.equals(candidate.getOrganization().getCompanyId()))
                .orElse(null);

        Map<String, String> uniqueRequiredSkillNames = new LinkedHashMap<>();
        opening.getSkills().stream()
                .map(skill -> skill.getSkillName().trim())
                .forEach(skillName -> uniqueRequiredSkillNames.putIfAbsent(
                        skillName.toLowerCase(Locale.ROOT), skillName));
        List<String> requiredSkillNames = new ArrayList<>(uniqueRequiredSkillNames.values());
        List<AgentSkillsMapping> agentSkills = agent == null
                ? List.of()
                : agentSkillsMappingRepository.findByAgentAgentIdAndIsActiveTrue(agentId);
        List<AgentRequirementSkillMatchVO> skillMatches = matchAgentSkills(
                requiredSkillNames, agentSkills, opening.getYearsOfExperience(), null);
        boolean matches = agent != null && !skillMatches.isEmpty()
                && skillMatches.stream().allMatch(skill -> skill.isSkillMatched() && skill.isExperienceMatched());

        return AgentOpeningValidationVO.builder()
                .agentId(agentId)
                .agentName(agent == null ? null : agent.getAgentName())
                .bpAgentEmail(agent == null ? null : agent.getMailId())
                .matches(matches)
                .minimumExperience(opening.getYearsOfExperience())
                .skills(skillMatches)
                .build();
    }

    @Transactional(readOnly = true)
    public Page<RequirementOpeningVO> getRequirementOpenings(
            Long orgId, Long requirementId, String search, int page, int size) {
        try {
            if (orgId == null || orgId <= 0 || requirementId == null || requirementId <= 0
                    || page < 0 || size <= 0) {
                throw invalid("orgId, requirementId, page and size");
            }

            RequirementMaster requirement = requirementMasterRepository
                    .findByRequirementIdAndIsActiveTrue(requirementId)
                    .orElseThrow(() -> new FlickzzDeskException(FlickzzDeskErrorCodes.DOES_NOT_EXIST,
                            "Requirement doesn't exist or is inactive"));
            Map<Long, RequirementOpening> openingsById = requirement.getOpenings().stream()
                    .collect(Collectors.toMap(
                            RequirementOpening::getOpeningId,
                            opening -> opening,
                            (first, second) -> first,
                            LinkedHashMap::new));

            Map<Long, List<RequirementResourceProposal>> proposalsByOpening = requirementResourceProposalRepository
                    .findAllByPartnerOrgIdAndRequirement_RequirementIdOrderByProposalIdDesc(orgId, requirementId)
                    .stream()
                    .filter(proposal -> Boolean.TRUE.equals(proposal.getIsActive()))
                    .collect(Collectors.groupingBy(
                            RequirementResourceProposal::getOpeningId,
                            LinkedHashMap::new,
                            Collectors.toList()));

            List<RequirementOpeningVO> openings = openingsById.values().stream()
                    .map(opening -> RequirementOpeningVO.builder()
                            .openingId(opening.getOpeningId())
                            .designation(opening.getDesignation())
                            .skills(opening.getOpeningSkills().stream()
                                    .map(mapping -> RequirementSkillVO.builder()
                                            .skillId(mapping.getSkill() == null
                                                    ? null : mapping.getSkill().getSkillId())
                                            .skillName(mapping.getSkillName())
                                            .build())
                                    .toList())
                            .yearsOfExperience(opening.getYearsOfExperience())
                            .requiredResourceCount(opening.getRequiredResourceCount())
                            .personResponsibleAgentId(opening.getPersonResponsibleAgentId())
                            .proposalCount(proposalsByOpening
                                    .getOrDefault(opening.getOpeningId(), List.of())
                                    .size())
                            .build())
                    .filter(opening -> matchesOpeningSearch(opening, search))
                    .toList();

            PageRequest pageable = PageRequest.of(page, size);
            int start = (int) Math.min((long) page * size, openings.size());
            int end = (int) Math.min((long) start + size, openings.size());
            return new PageImpl<>(openings.subList(start, end), pageable, openings.size());
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in getRequirementOpenings method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private boolean matchesOpeningSearch(RequirementOpeningVO opening, String search) {
        if (!StringUtils.hasText(search)) {
            return true;
        }
        String searchableText = String.join(" ",
                Objects.toString(opening.getOpeningId(), ""),
                Objects.toString(opening.getDesignation(), ""),
                Objects.toString(opening.getRequiredResourceCount(), ""),
                Objects.toString(opening.getYearsOfExperience(), ""),
                opening.getSkills().stream()
                        .map(skill -> Objects.toString(skill.getSkillName(), ""))
                        .collect(Collectors.joining(" ")));
        return searchableText.toLowerCase(Locale.ROOT).contains(search.trim().toLowerCase(Locale.ROOT));
    }

    @Transactional(readOnly = true)
    public Page<ProposedRequirementVO> getProposedRequirements(
            Long partnerOrgId, String requirementCode, String partnerCompany,
            String proposedBy, String requirementName, String search, int page, int size) {
        try {
            if (partnerOrgId == null || partnerOrgId <= 0 || page < 0 || size <= 0) {
                throw invalid("partnerOrgId, page and size");
            }

            Map<Long, RequirementResourceProposal> latestProposalByRequirement = new LinkedHashMap<>();
            requirementResourceProposalRepository.findAllByPartnerOrgIdOrderByProposalIdDesc(partnerOrgId)
                    .forEach(proposal -> latestProposalByRequirement.putIfAbsent(
                            proposal.getRequirement().getRequirementId(), proposal));

            List<ProposedRequirementVO> proposedRequirements = latestProposalByRequirement.values().stream()
                    .map(proposal -> {
                        RequirementMaster requirement = proposal.getRequirement();
                        RequirementMasterVO requirementVO = toVO(requirement);
                        return ProposedRequirementVO.builder()
                                .requirementId(requirementVO.getRequirementId())
                                .requirementName(requirementVO.getRequirementName())
                                .requirementCode(requirementVO.getRequirementCode())
                                .requirementOrgId(requirementVO.getCompanyId())
                                .requirementOrgName(requirementVO.getCompanyName())
                                .proposedByName(proposal.getCreatedBy() == null || proposal.getCreatedBy() <= 0
                                        ? null
                                        : commonService.loadUserNameByUserId(proposal.getCreatedBy(),
                                        Boolean.TRUE.equals(proposal.getIsCreatorAdmin())))
                                .minimumExperience(requirementVO.getMinimumExperience())
                                .maximumExperience(requirementVO.getMaximumExperience())
                                .numberOfResources(requirementVO.getNumberOfResources())
                                .isActive(requirementVO.getIsActive())
                                .openings(requirementVO.getOpenings())
                                .build();
                    })
                    .toList();

            String partnerCompanyName = StringUtils.hasText(partnerCompany) || StringUtils.hasText(search)
                    ? companyMasterRepository.findByCompanyId(partnerOrgId)
                    .map(CompanyMaster::getCompanyName)
                    .orElse(null)
                    : null;

            String normalizedSearch = normalizeFilter(search);
            String normalizedPartnerCompany = normalizeFilter(partnerCompany);
            List<ProposedRequirementVO> filteredRequirements = proposedRequirements.stream()
                    .filter(proposal -> matchesFilter(proposal.getRequirementCode(), requirementCode))
                    .filter(proposal -> matchesFilter(partnerCompanyName, normalizedPartnerCompany))
                    .filter(proposal -> matchesFilter(proposal.getProposedByName(), proposedBy))
                    .filter(proposal -> matchesFilter(proposal.getRequirementName(), requirementName))
                    .filter(proposal -> !StringUtils.hasText(normalizedSearch)
                            || matchesFilter(proposal.getRequirementCode(), normalizedSearch)
                            || matchesFilter(partnerCompanyName, normalizedSearch)
                            || matchesFilter(proposal.getProposedByName(), normalizedSearch)
                            || matchesFilter(proposal.getRequirementName(), normalizedSearch))
                    .toList();

            PageRequest pageable = PageRequest.of(page, size);
            int start = (int) Math.min((long) page * size, filteredRequirements.size());
            int end = (int) Math.min((long) start + size, filteredRequirements.size());
            return new PageImpl<>(filteredRequirements.subList(start, end), pageable, filteredRequirements.size());
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in getProposedRequirements method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    @Transactional(readOnly = true)
    public Page<RequirementResourceProposalVO> getOpeningProposals(OpeningProposalsRequestVO request) {
        try {
            if (request == null) {
                throw invalid("request");
            }
            Long openingId = request.getOpeningId();
            Long partnerOrgId = request.getPartnerOrgId();
            int page = request.getPage() == null ? 0 : request.getPage();
            int size = request.getSize() == null ? 10 : request.getSize();
            if (openingId == null || openingId <= 0 || partnerOrgId == null || partnerOrgId <= 0
                    || page < 0 || size <= 0) {
                throw invalid("openingId, partnerOrgId, page and size");
            }

            List<RequirementResourceProposal> proposals = requirementResourceProposalRepository
                    .findAllByOpeningIdAndPartnerOrgIdOrderByProposalIdDesc(openingId, partnerOrgId)
                    .stream()
                    .filter(proposal -> matchesProposalSearch(proposal, request.getSearch()))
                    .toList();
            PageRequest pageable = PageRequest.of(page, size);
            int start = (int) Math.min((long) page * size, proposals.size());
            int end = (int) Math.min((long) start + size, proposals.size());
            List<RequirementResourceProposalVO> proposalVOs = proposals.subList(start, end).stream()
                    .map(proposal -> RequirementResourceProposalVO.builder()
                            .proposalId(proposal.getProposalId())
                            .requirementId(proposal.getRequirement().getRequirementId())
                            .openingId(proposal.getOpeningId())
                            .requirementOrgId(proposal.getRequirementOrgId())
                            .partnerOrgId(proposal.getPartnerOrgId())
                            .partnerAgentId(proposal.getPartnerAgentId())
                            .matches(proposal.getMatches())
                            .proposalDetails(readProposalDetails(proposal.getProposalDetails()))
                            .isActive(proposal.getIsActive())
                            .createdBy(proposal.getCreatedBy())
                            .updatedBy(proposal.getUpdatedBy())
                            .isCreatorAdmin(proposal.getIsCreatorAdmin())
                            .isUpdaterAdmin(proposal.getIsUpdaterAdmin())
                            .createdAt(proposal.getCreatedAt())
                            .updatedAt(proposal.getUpdatedAt())
                            .build())
                    .toList();
            return new PageImpl<>(proposalVOs, pageable, proposals.size());
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in getOpeningProposals method in RequirementService", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private boolean matchesProposalSearch(RequirementResourceProposal proposal, String search) {
        if (!StringUtils.hasText(search)) {
            return true;
        }
        String searchableText = String.join(" ",
                Objects.toString(proposal.getProposalId(), ""),
                Objects.toString(proposal.getRequirement().getRequirementId(), ""),
                Objects.toString(proposal.getOpeningId(), ""),
                Objects.toString(proposal.getRequirementOrgId(), ""),
                Objects.toString(proposal.getPartnerOrgId(), ""),
                Objects.toString(proposal.getPartnerAgentId(), ""),
                Objects.toString(proposal.getMatches(), ""),
                Objects.toString(proposal.getIsActive(), ""),
                Objects.toString(proposal.getCreatedBy(), ""),
                Objects.toString(proposal.getUpdatedBy(), ""),
                Objects.toString(proposal.getProposalDetails(), ""));
        return searchableText.toLowerCase(Locale.ROOT).contains(search.trim().toLowerCase(Locale.ROOT));
    }

    private JsonNode readProposalDetails(String proposalDetails) {
        try {
            return proposalDetails == null ? null : objectMapper.readTree(proposalDetails);
        } catch (Exception e) {
            log.error("Unable to parse proposal details", e);
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private String normalizeFilter(String filter) {
        return StringUtils.hasText(filter) ? filter.trim() : null;
    }

    private boolean matchesFilter(String value, String filter) {
        return !StringUtils.hasText(filter) || (value != null
                && value.toLowerCase(Locale.ROOT).contains(filter.trim().toLowerCase(Locale.ROOT)));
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

            List<AgentMasterVO> response = agentMasterRepository.saveAll(assignments).stream()
                    .map(commonMapper::toAgentMasterVO)
                    .toList();
            recordRequirementAudit("ASSIGN_MANPOWER", requirement.getRequirementId(),
                    serializeAuditValue(Map.of("assignedAgentCount", response.size())),
                    null, "[\"assignedAgents\"]", requirement.getCreatedBy(), organization.getCompanyId());
            return response;
        } catch (FlickzzDeskException e) {
            recordRequirementException(e, "ASSIGN_MANPOWER",
                    request == null ? null : request.getRequirementId(),
                    null, request == null ? null : request.getOrgId());
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            recordRequirementException(e, "ASSIGN_MANPOWER",
                    request == null ? null : request.getRequirementId(),
                    null, request == null ? null : request.getOrgId());
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error assigning manpower to requirement {}",
                    request == null ? null : request.getRequirementId(), e);
            recordRequirementException(e, "ASSIGN_MANPOWER",
                    request == null ? null : request.getRequirementId(),
                    null, request == null ? null : request.getOrgId());
            throw new FlickzzDeskException(FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE);
        }
    }

    private record ResolvedSkill(String key, SkillMaster skill, String skillName) {
    }
}
