package com.flickzz.desk.repo;

import com.flickzz.desk.model.RequirementResourceProposal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RequirementResourceProposalRepository
        extends JpaRepository<RequirementResourceProposal, Long> {

    List<RequirementResourceProposal> findAllByPartnerOrgIdAndRequirement_RequirementIdOrderByProposalIdDesc(
            Long partnerOrgId, Long requirementId);

    List<RequirementResourceProposal> findAllByOpeningIdAndPartnerOrgIdOrderByProposalIdDesc(
            Long openingId, Long partnerOrgId);

    List<RequirementResourceProposal> findAllByPartnerOrgIdOrderByProposalIdDesc(Long partnerOrgId);
}
