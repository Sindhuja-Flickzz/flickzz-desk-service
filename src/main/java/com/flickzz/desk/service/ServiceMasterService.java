package com.flickzz.desk.service;

import com.flickzz.desk.exception.FlickzzDeskException;
import com.flickzz.desk.model.CompanyMaster;
import com.flickzz.desk.model.ServiceMaster;
import com.flickzz.desk.repo.CompanyMasterRepository;
import com.flickzz.desk.repo.ServiceMasterRepository;
import com.flickzz.desk.vo.ServiceMasterVO;
import com.flickzz.desk.vo.request.ServiceMasterCreateRequestVO;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.flickzz.desk.config.FlickzzDeskConstants.ACTIVE;
import static com.flickzz.desk.config.FlickzzDeskConstants.DEACTIVATE;
import static com.flickzz.desk.config.FlickzzDeskUtility.getDescription;
import static com.flickzz.desk.exception.FlickzzDeskErrorCodes.*;

@Service
public class ServiceMasterService {

    private final ServiceMasterRepository serviceMasterRepository;
    private final CompanyMasterRepository companyMasterRepository;

    public ServiceMasterService(ServiceMasterRepository serviceMasterRepository,
                                CompanyMasterRepository companyMasterRepository) {
        this.serviceMasterRepository = serviceMasterRepository;
        this.companyMasterRepository = companyMasterRepository;
    }

    @Transactional
    public List<ServiceMasterVO> createServices(ServiceMasterCreateRequestVO request) {
        if (request == null || request.getServiceName() == null || request.getServiceName().isEmpty()) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "At least one service is required"));
        }
        if (request.getCompanyId() == null || request.getCompanyId() <= 0) {
            throw invalidField("Company ID");
        }
        if (request.getCreatedBy() == null || request.getCreatedBy() <= 0) {
            throw invalidField("Created By");
        }
        if (request.getIsCreatedByAdmin() == null) {
            throw invalidField("Creator Admin");
        }

        CompanyMaster company = companyMasterRepository.findByCompanyIdAndIsActiveTrue(request.getCompanyId())
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "Company")));

        Set<String> requestedNames = new HashSet<>();
        List<ServiceMaster> services = new ArrayList<>(request.getServiceName().size());
        for (String name : request.getServiceName()) {
            validateName(name);
            String serviceName = name.trim();
            if (!requestedNames.add(serviceName)) {
                throw alreadyExists();
            }
            checkNameAvailable(serviceName, request.getCompanyId(), null);

            services.add(ServiceMaster.builder()
                    .serviceName(serviceName)
                    .company(company)
                    .isActive(request.getIsActive() == null ? ACTIVE : request.getIsActive())
                    .createdBy(request.getCreatedBy())
                    .isCreatorAdmin(request.getIsCreatedByAdmin())
                    .isUpdaterAdmin(Boolean.FALSE)
                    .build());
        }

        try {
            return serviceMasterRepository.saveAllAndFlush(services).stream()
                    .map(ServiceMasterService::toVO)
                    .toList();
        } catch (DataIntegrityViolationException e) {
            throw alreadyExists();
        }
    }

    private FlickzzDeskException invalidField(String field) {
        return new FlickzzDeskException(INVALID_FIELD,
                getDescription(INVALID_FIELD.getDescription(), field));
    }

    private void validateName(String serviceName) {
        if (serviceName == null || serviceName.isBlank() || serviceName.trim().length() > 100) {
            throw invalidField("Service Name");
        }
    }

    private FlickzzDeskException alreadyExists() {
        return new FlickzzDeskException(ALREADY_EXISTS,
                getDescription(ALREADY_EXISTS.getDescription(), "Service name"));
    }

    private void checkNameAvailable(String serviceName, Long companyId, Long excludedServiceId) {
        serviceMasterRepository.findByServiceNameAndCompany_CompanyId(serviceName, companyId)
                .filter(existing -> !existing.getServiceId().equals(excludedServiceId))
                .ifPresent(existing -> {
                    if (Boolean.TRUE.equals(existing.getIsActive())) {
                        throw alreadyExists();
                    }
                    throw new FlickzzDeskException(DELETED_ERROR,
                            getDescription(DELETED_ERROR.getDescription(), "Service name"));
                });
    }

    private static ServiceMasterVO toVO(ServiceMaster service) {
        return ServiceMasterVO.builder()
                .serviceId(service.getServiceId())
                .serviceName(service.getServiceName())
                .companyId(service.getCompany().getCompanyId())
                .isActive(service.getIsActive())
                .createdBy(service.getCreatedBy())
                .updatedBy(service.getUpdatedBy())
                .isCreatedByAdmin(service.getIsCreatorAdmin())
                .isUpdatedByAdmin(service.getIsUpdaterAdmin())
                .createdAt(service.getCreatedAt())
                .updatedAt(service.getUpdatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public List<ServiceMasterVO> listServices(Long companyId, boolean activeOnly) {
        if (companyId == null || companyId <= 0) {
            throw invalidField("Company ID");
        }
        if (!companyMasterRepository.existsById(companyId)) {
            throw new FlickzzDeskException(DOES_NOT_EXIST,
                    getDescription(DOES_NOT_EXIST.getDescription(), "Company"));
        }

        List<ServiceMaster> services = activeOnly
                ? serviceMasterRepository.findByCompany_CompanyIdAndIsActiveTrueOrderByServiceNameAsc(companyId)
                : serviceMasterRepository.findByCompany_CompanyIdOrderByServiceNameAsc(companyId);
        return services.stream().map(ServiceMasterService::toVO).toList();
    }

    @Transactional
    public void deleteService(Long serviceId, Long companyId) {
        ServiceMaster service = findService(serviceId, companyId);
        service.setIsActive(DEACTIVATE);
        serviceMasterRepository.save(service);
    }

    private ServiceMaster findService(Long serviceId, Long companyId) {
        if (serviceId == null || serviceId <= 0) {
            throw invalidField("Service ID");
        }
        return serviceMasterRepository.findByServiceIdAndCompany_CompanyId(serviceId, companyId)
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "Service")));
    }
}
