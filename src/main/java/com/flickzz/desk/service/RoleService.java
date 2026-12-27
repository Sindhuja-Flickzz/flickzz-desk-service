package com.flickzz.desk.service;

import static com.flickzz.desk.config.FlickzzDeskConstants.ACTIVE;
import static com.flickzz.desk.config.FlickzzDeskConstants.COMPANY;
import static com.flickzz.desk.config.FlickzzDeskConstants.DEACTIVATE;
import static com.flickzz.desk.config.FlickzzDeskConstants.ROLE;
import static com.flickzz.desk.config.FlickzzDeskConstants.ROLE_NAME;
import static com.flickzz.desk.config.FlickzzDeskUtility.generateLog;
import static com.flickzz.desk.config.FlickzzDeskUtility.getDescription;
import static com.flickzz.desk.exception.FlickzzDeskErrorCodes.ALREADY_EXISTS;
import static com.flickzz.desk.exception.FlickzzDeskErrorCodes.DEFAULT_ERROR_CODE;
import static com.flickzz.desk.exception.FlickzzDeskErrorCodes.DOES_NOT_EXIST;
import static com.flickzz.desk.exception.FlickzzDeskErrorCodes.INVALID_FIELD;
import static com.flickzz.desk.exception.FlickzzDeskErrorCodes.INACTIVE_ERROR;
import static com.flickzz.desk.exception.FlickzzDeskErrorCodes.NO_DATA;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.flickzz.desk.exception.FlickzzDeskException;
import com.flickzz.desk.mapper.CommonMapper;
import com.flickzz.desk.model.CompanyMaster;
import com.flickzz.desk.model.RoleMaster;
import com.flickzz.desk.repo.CompanyMasterRepository;
import com.flickzz.desk.repo.RoleMasterRepository;
import com.flickzz.desk.vo.RoleMasterVO;
import com.flickzz.desk.vo.request.RoleRequestVO;

import tools.jackson.databind.ObjectMapper;

@Service
public class RoleService {

    private static final Logger log = LoggerFactory.getLogger(RoleService.class);

    @Autowired
    private RoleMasterRepository roleMasterRepository;

    @Autowired
    private CompanyMasterRepository companyMasterRepository;

    @Autowired
    private CommonMapper mapper;

    @Autowired
    private AuditService auditService;

    @Autowired
    private ObjectMapper objectMapper;

    @Transactional
    public List<RoleMasterVO> createRoles(RoleRequestVO request) {
        log.info(generateLog("createRoles", this.getClass().getName()));
        try {
            if (request == null) {
                throw new FlickzzDeskException(NO_DATA, NO_DATA.getDescription());
            }

            List<RoleMasterVO> response = new ArrayList<>();
            validateCreateRequest(request);

            CompanyMaster company = companyMasterRepository
                    .findByCompanyIdAndIsActiveTrue(request.getCompanyId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), COMPANY)));

            for (String requestedRoleName : request.getRoleName()) {
                if (requestedRoleName == null || requestedRoleName.isBlank()
                        || requestedRoleName.trim().length() > 100) {
                    throw new FlickzzDeskException(INVALID_FIELD,
                            getDescription(INVALID_FIELD.getDescription(), ROLE_NAME));
                }
                String roleName = requestedRoleName.trim();
                RoleMaster existing = roleMasterRepository
                        .findByRoleNameAndCompany_CompanyId(roleName, request.getCompanyId())
                        .orElse(null);

                RoleMaster saved;
                if (existing != null) {
                    if (Boolean.TRUE.equals(existing.getIsActive())) {
                        throw new FlickzzDeskException(ALREADY_EXISTS,
                                getDescription(ALREADY_EXISTS.getDescription(), roleName));
                    }
                    String oldValue = serializeRole(existing);
                    existing.setIsActive(ACTIVE);
                    existing.setUpdatedBy(request.getUpdatedBy() != null
                            ? request.getUpdatedBy() : request.getCreatedBy());
                    existing.setIsUpdaterAdmin(Boolean.TRUE.equals(request.getIsUpdatedByAdmin()));
                    saved = roleMasterRepository.save(existing);
                    recordRoleAudit(saved, "ACTIVATE", oldValue, saved.getUpdatedBy(), "ACTIVATE");
                } else {
                    saved = roleMasterRepository.save(RoleMaster.builder()
                            .roleName(roleName)
                            .company(company)
                            .createdBy(request.getCreatedBy())
                            .isCreatorAdmin(Boolean.TRUE.equals(request.getIsCreatedByAdmin()))
                            .build());
                    recordRoleAudit(saved, "CREATE", null, saved.getCreatedBy(), "CREATE");
                }
                response.add(mapper.toRoleMasterVO(saved));
            }
            return response;
        } catch (FlickzzDeskException e) {
            recordExceptionAudit(e, request == null ? null : request.getCreatedBy(), "CREATE");
            throw e;
        } catch (Exception e) {
            log.error("Exception in createRoles method in RoleService", e);
            recordExceptionAudit(e, request == null ? null : request.getCreatedBy(), "CREATE");
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    @Transactional(readOnly = true)
    public List<RoleMasterVO> listRoles(Long orgId) {
        log.info(generateLog("listRoles", this.getClass().getName()));
        try {
            if (orgId == null || orgId <= 0) {
                throw new FlickzzDeskException(INVALID_FIELD,
                        getDescription(INVALID_FIELD.getDescription(), "Organization Id"));
            }
            companyMasterRepository.findByCompanyIdAndIsActiveTrue(orgId)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), COMPANY)));
            return roleMasterRepository.findByCompany_CompanyIdAndIsActiveTrue(orgId).stream()
                    .map(mapper::toRoleMasterVO).toList();
        } catch (FlickzzDeskException e) {
            throw e;
        } catch (Exception e) {
            log.error("Exception in listRoles method in RoleService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    @Transactional
    public void deleteRole(Long roleId, Long orgId, Long userId, Boolean isUserAdmin) {
        log.info(generateLog("deleteRole", this.getClass().getName()));
        try {
            if (roleId == null || roleId <= 0 || orgId == null || orgId <= 0
                    || userId == null || userId <= 0) {
                throw new FlickzzDeskException(INVALID_FIELD,
                        getDescription(INVALID_FIELD.getDescription(), "Role delete data"));
            }

            RoleMaster role = roleMasterRepository.findByRoleId(roleId)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), ROLE)));
            if (role.getCompany() == null || !orgId.equals(role.getCompany().getCompanyId())) {
                throw new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), ROLE));
            }
            if (!Boolean.TRUE.equals(role.getIsActive())) {
                throw new FlickzzDeskException(INACTIVE_ERROR,
                        getDescription(INACTIVE_ERROR.getDescription(), ROLE));
            }

            String oldValue = serializeRole(role);
            role.setIsActive(DEACTIVATE);
            role.setUpdatedBy(userId);
            role.setIsUpdaterAdmin(Boolean.TRUE.equals(isUserAdmin));
            RoleMaster saved = roleMasterRepository.save(role);
            recordRoleAudit(saved, "DELETE", oldValue, userId, "DELETE");
        } catch (FlickzzDeskException e) {
            recordExceptionAudit(e, userId, "DELETE");
            throw e;
        } catch (Exception e) {
            log.error("Exception in deleteRole method in RoleService", e);
            recordExceptionAudit(e, userId, "DELETE");
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    private void validateCreateRequest(RoleRequestVO request) {
        if (request.getRoleName() == null || request.getRoleName().isEmpty()) {
            throw new FlickzzDeskException(INVALID_FIELD,
                    getDescription(INVALID_FIELD.getDescription(), ROLE_NAME));
        }
        if (request.getCompanyId() == null || request.getCompanyId() <= 0) {
            throw new FlickzzDeskException(INVALID_FIELD,
                    getDescription(INVALID_FIELD.getDescription(), "Organization Id"));
        }
        if (request.getCreatedBy() == null || request.getCreatedBy() <= 0) {
            throw new FlickzzDeskException(INVALID_FIELD,
                    getDescription(INVALID_FIELD.getDescription(), "Created By"));
        }
    }

    private void recordRoleAudit(RoleMaster role, String action, String oldValue,
                                 Long userId, String changedFieldsAction) {
        auditService.recordAudit(mapper.toSystemAuditRequest(
                "Settings", "Role", "RoleMaster", role.getRoleId(), action,
                serializeRole(role), oldValue,
                "[\"roleName\",\"companyId\",\"isActive\",\"updatedBy\",\"isUpdaterAdmin\"]",
                userId, "SYSTEM",
                role.getCompany() != null ? role.getCompany().getCompanyId() : null,
                "SUCCESS", null));
    }

    private void recordExceptionAudit(Exception e, Long userId, String action) {
        auditService.recordExceptionAudit(mapper.toSystemAuditRequest(
                "Settings", "Role", "RoleMaster", null, action, null, null, null,
                userId, "SYSTEM", null, "FAILED", e.getMessage()), e);
    }

    private String serializeRole(RoleMaster role) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("roleId", role.getRoleId());
        snapshot.put("roleName", role.getRoleName());
        snapshot.put("companyId", role.getCompany() != null ? role.getCompany().getCompanyId() : null);
        snapshot.put("isActive", role.getIsActive());
        snapshot.put("createdBy", role.getCreatedBy());
        snapshot.put("updatedBy", role.getUpdatedBy());
        snapshot.put("isCreatorAdmin", role.getIsCreatorAdmin());
        snapshot.put("isUpdaterAdmin", role.getIsUpdaterAdmin());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (Exception e) {
            log.error("Unable to serialize role audit snapshot", e);
            return null;
        }
    }
}
