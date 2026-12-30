package com.flickzz.desk.repo;

import com.flickzz.desk.model.BusinessPartner;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Date;
import java.util.List;
import java.util.Optional;

@Repository
public interface BusinessPartnerRepository extends JpaRepository<BusinessPartner, Long> {

    @EntityGraph(attributePaths = "requirements")
    @Query("""
            SELECT DISTINCT bp
            FROM BusinessPartner bp
            WHERE bp.isActive = :active
              AND (
                    bp.company.companyId = :companyId
                 OR bp.mappedCompany.companyId = :companyId
              )
            """)
    List<BusinessPartner> findActivePartnersByCompany(@Param("companyId") Long companyId,
                                                      @Param("active") boolean active);

    @EntityGraph(attributePaths = "requirements")
    @Query("""
            SELECT DISTINCT bp
            FROM BusinessPartner bp
            WHERE (
                    bp.company.companyId = :companyId
                 OR bp.mappedCompany.companyId = :companyId
              )
            """)
    List<BusinessPartner> findPartnersByCompany(@Param("companyId") Long companyId);

    @Query(value = """
            SELECT COUNT(*)
            FROM FD_BUSINESS_PARTNER
            WHERE (
                    (COMPANY_ID = :companyId AND MAPPING_ID = :mappedCompanyId)
                 OR (COMPANY_ID = :mappedCompanyId AND MAPPING_ID = :companyId)
            )
            AND IS_ACTIVE = TRUE
            """, nativeQuery = true)
    long existsBusinessPartnerMapping(@Param("companyId") Long companyId,
                                      @Param("mappedCompanyId") Long mappedCompanyId);

    @Query("""
            SELECT bp
            FROM BusinessPartner bp
            WHERE bp.isActive = true
              AND bp.validTo IS NOT NULL
              AND bp.validTo <= :now
            """)
    List<BusinessPartner> findExpiredActivePartners(@Param("now") Date now);

    Optional<BusinessPartner> findByBusinessPartnerIdAndIsActive(Long businessPartnerId, Boolean active);

    @EntityGraph(attributePaths = "mappedCompany")
    List<BusinessPartner> findByCompany_CompanyIdAndRequirements_RequirementIdAndIsActiveTrueOrderByBusinessPartnerIdDesc(
            Long companyId, Long requirementId);

    @Query(value = """
            SELECT *
            FROM FD_BUSINESS_PARTNER
            WHERE (
            		(COMPANY_ID = :companyId AND MAPPING_ID = :mappedCompanyId)
            	 OR (COMPANY_ID = :mappedCompanyId AND MAPPING_ID = :companyId)
            )
            ORDER BY VERSION DESC
            LIMIT 1
            """, nativeQuery = true)
    Optional<BusinessPartner> getBusinessPartnerMapping(Long companyId, Long mappedCompanyId);
}