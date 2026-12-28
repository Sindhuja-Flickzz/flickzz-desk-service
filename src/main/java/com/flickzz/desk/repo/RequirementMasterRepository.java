package com.flickzz.desk.repo;

import com.flickzz.desk.model.RequirementMaster;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RequirementMasterRepository extends JpaRepository<RequirementMaster, Long> {

    boolean existsByCompany_CompanyIdAndRequirementCode(Long companyId, String requirementCode);

    boolean existsByCompany_CompanyIdAndRequirementCodeAndRequirementIdNot(
            Long companyId, String requirementCode, Long requirementId);

    @EntityGraph(attributePaths = {"requirementSkills", "requirementSkills.skill"})
    Optional<RequirementMaster> findByRequirementIdAndCompany_CompanyIdAndIsActiveTrue(
            Long requirementId, Long companyId);

    @EntityGraph(attributePaths = {"requirementSkills", "requirementSkills.skill"})
    Optional<RequirementMaster> findByRequirementIdAndCompany_CompanyId(
            Long requirementId, Long companyId);

    @EntityGraph(attributePaths = {"requirementSkills", "requirementSkills.skill"})
    List<RequirementMaster> findAllByCompany_CompanyIdOrderByRequirementIdDesc(Long companyId);

    @EntityGraph(attributePaths = {"requirementSkills", "requirementSkills.skill"})
    List<RequirementMaster> findAllByCompany_CompanyIdAndIsActiveTrueOrderByRequirementIdDesc(Long companyId);

    List<RequirementMaster> findAllByCompany_CompanyIdAndRequirementCodeStartingWith(
            Long companyId, String requirementCodePrefix);
}
