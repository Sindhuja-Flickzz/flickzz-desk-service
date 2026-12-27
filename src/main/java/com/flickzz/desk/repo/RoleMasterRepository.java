package com.flickzz.desk.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.flickzz.desk.model.RoleMaster;

public interface RoleMasterRepository extends JpaRepository<RoleMaster, Long> {

    Optional<RoleMaster> findByRoleId(Long roleId);

    Optional<RoleMaster> findByRoleNameAndCompany_CompanyId(String roleName, Long companyId);

    List<RoleMaster> findByCompany_CompanyIdAndIsActiveTrue(Long companyId);

    List<RoleMaster> findByCompany_CompanyId(Long companyId);
}
