package com.flickzz.desk.repo;

import com.flickzz.desk.model.RequirementMaster;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RequirementMasterRepository extends JpaRepository<RequirementMaster, Long> {

    boolean existsByCompany_CompanyIdAndRequirementCode(Long companyId, String requirementCode);

    boolean existsByCompany_CompanyIdAndRequirementCodeAndRequirementIdNot(
            Long companyId, String requirementCode, Long requirementId);

    Optional<RequirementMaster> findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(
            Long requirementId, Long companyId);

    Optional<RequirementMaster> findByRequirementIdAndCompany_CompanyId(
            Long requirementId, Long companyId);

    List<RequirementMaster> findAllByCompany_CompanyIdOrderByRequirementIdDesc(Long companyId);

    List<RequirementMaster> findAllByCompany_CompanyIdAndIsActiveTrueOrderByRequirementIdDesc(Long companyId);

    @EntityGraph(attributePaths = "openings")
    @Query("""
            SELECT DISTINCT requirement
            FROM BusinessPartner bp, RequirementMaster requirement
            WHERE bp.isActive = true AND
              requirement.isActive = true
              AND ((bp.company.companyId = :orgId
                    AND requirement.company.companyId = bp.mappedCompany.companyId AND requirement.company.companyId != :orgId)
                   OR (bp.mappedCompany.companyId = :orgId
                       AND requirement.company.companyId = bp.company.companyId AND requirement.company.companyId != :orgId))
            ORDER BY requirement.requirementId DESC
            """)
    List<RequirementMaster> findAllByActiveBP(
            @Param("orgId") Long orgId);

    List<RequirementMaster> findAllByCompany_CompanyIdAndRequirementCodeStartingWith(
            Long companyId, String requirementCodePrefix);

    Optional<RequirementMaster> findByRequirementIdAndIsActiveTrue(Long requirementId);
}
