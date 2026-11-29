package com.flickzz.desk.repo;

import com.flickzz.desk.model.WorkItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WorkItemRepository extends JpaRepository<WorkItem, Long> {

    List<WorkItem> findByCompany_CompanyIdAndIsActiveTrue(Long companyId);

    Optional<WorkItem> findByParentItem_ItemIdAndCompany_CompanyIdAndIsActiveTrue(Long parentItemId, Long companyId);

    Optional<WorkItem> findByCode(String code);

    Optional<WorkItem> findByItemIdAndCompany_CompanyId(Long itemId, Long companyId);

    Optional<WorkItem> findByCodeAndIsActiveTrue(String item);

    Optional<WorkItem> findByCodeAndCompany_CompanyIdAndIsActiveTrue(String item, Long companyId);
}