package com.flickzz.desk.repo;

import com.flickzz.desk.model.SkillMaster;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SkillMasterRepository extends JpaRepository<SkillMaster, Long> {

    Optional<SkillMaster> findBySkillId(Long skillId);

    Optional<SkillMaster> findBySkillNameAndCompany_CompanyId(String skillName, Long companyId);

    Optional<SkillMaster> findBySkillNameAndCompany_CompanyIdAndIsActiveTrue(String skillName, Long companyId);

    Optional<SkillMaster> findBySkillIdAndCompany_CompanyIdAndIsActiveTrue(Long skillId, Long companyId);

    List<SkillMaster> findAllByCompany_CompanyId(Long companyId);

    List<SkillMaster> findAllByCompany_CompanyIdAndIsActiveTrue(Long companyId);
}
