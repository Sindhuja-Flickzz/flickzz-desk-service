package com.flickzz.desk.repo;

import com.flickzz.desk.model.ServiceMaster;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ServiceMasterRepository extends JpaRepository<ServiceMaster, Long> {

    Optional<ServiceMaster> findByServiceNameAndCompany_CompanyId(String serviceName, Long companyId);

    List<ServiceMaster> findByCompany_CompanyIdOrderByServiceNameAsc(Long companyId);

    List<ServiceMaster> findByCompany_CompanyIdAndIsActiveTrueOrderByServiceNameAsc(Long companyId);

    Optional<ServiceMaster> findByServiceIdAndCompany_CompanyId(Long serviceId, Long companyId);
}
