package com.flickzz.desk.repo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.flickzz.desk.model.AgentMaster;
import com.flickzz.desk.model.User;

public interface AgentMasterRepository extends JpaRepository<AgentMaster, Long> {

	boolean existsByAgentNameAndIsActiveTrue(String agentName);

	Optional<AgentMaster> findByUser_UserIdAndOrganization_CompanyIdAndIsActiveTrue(Long userId, Long organizationId);

	Optional<AgentMaster> findByUser_UserIdAndOrganization_CompanyId(Long userId, Long organizationId);

	Optional<AgentMaster> findFirstByUser_UserIdAndIsActiveTrueOrderByAgentIdAsc(Long userId);

	boolean existsByUser_UserIdAndOrganization_CompanyId(Long userId, Long organizationId);

	List<AgentMaster> findAllByOrganization_CompanyId(Long orgId);

	Optional<AgentMaster> findFirstByMailIdAndIsActiveTrueOrderByAgentIdAsc(String emailId);

	Optional<AgentMaster> findFirstByMailIdIgnoreCaseAndOrganization_CompanyIdAndIsActiveTrueOrderByAgentIdAsc(
			String emailId, Long organizationId);

    boolean existsByCalendarMaster_CalendarIdAndIsActiveTrue(Long calendarId);

	List<AgentMaster> findAllByOrganization_CompanyIdAndIsActiveTrue(Long orgId);

	List<AgentMaster> findAllByOrganization_CompanyIdAndOrganizationRole_RoleIdAndIsActiveTrue(
			Long organizationId, Long roleId);
}
