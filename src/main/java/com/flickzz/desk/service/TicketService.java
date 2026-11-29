package com.flickzz.desk.service;

import com.flickzz.desk.exception.FlickzzDeskException;
import com.flickzz.desk.mapper.CommonMapper;
import com.flickzz.desk.model.*;
import com.flickzz.desk.repo.*;
import com.flickzz.desk.service.notification.NotificationService;
import com.flickzz.desk.vo.*;
import com.flickzz.desk.vo.request.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.flickzz.desk.config.FlickzzDeskConstants.*;
import static com.flickzz.desk.config.FlickzzDeskUtility.generateLog;
import static com.flickzz.desk.config.FlickzzDeskUtility.getDescription;
import static com.flickzz.desk.exception.FlickzzDeskErrorCodes.*;

@Service
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);
    private static final String RITM_REQUEST_TYPE = "RITM";
    @Autowired
    CommonMapper mapper;
    @Autowired
    private TicketTypeMasterRepository ticketTypeMasterRepository;
    @Value("${ritm.attachment.base-path}")
    private String ritmAttachmentBasePath;
    @Value("${ritm.storage.type}")
    private String ritmStorageType;
    @Autowired
    private TicketMasterRepository ticketMasterRepository;
    @Autowired
    private TicketAgentAllocationRepository ticketAgentAllocationRepository;
    @Autowired
    private TicketClosureApprovalConfigService ticketClosureApprovalConfigService;
    @Autowired
    private TicketApproverRepository ticketApproverRepository;
    @Autowired
    private TicketApproverRemarkRepository ticketApproverRemarkRepository;
    @Autowired
    private ApprovalRepository approvalRepository;
    @Autowired
    private RequestApproverConfigRepository requestApproverConfigRepository;
    @Autowired
    private RequestApproverRepository requestApproverRepository;
    @Autowired
    private CompanyMasterRepository companyMasterRepository;
    @Autowired
    private AgentMasterRepository agentMasterRepository;
    @Autowired
    private BPCategoryRepository categoryRepository;
    @Autowired
    private BPSubCategoryRepository subCategoryRepository;
    @Autowired
    private BPSupportGroupRepository supportGroupRepository;
    @Autowired
    private BPPriorityRepository priorityRepository;
    @Autowired
    private BPSlaRepository bpSlaRepository;
    @Autowired
    private TicketAttachmentRepository ticketAttachmentRepository;
    @Autowired
    private TicketWatchlistRepository ticketWatchlistRepository;
    @Autowired
    private TicketCommentRepository ticketCommentRepository;
    @Autowired
    private TicketAuditRepository ticketAuditRepository;
    @Autowired
    private TicketAuditDetailRepository ticketAuditDetailRepository;
    @Autowired
    private BPSupportGroupManagerRepository supportGroupManagerRepository;
    @Autowired
    private BPSupportGroupMemberRepository supportGroupMemberRepository;
    @Autowired
    private RequestConfigRepository requestConfigRepository;
    @Autowired
    private RequestTypeMasterRepository requestTypeRepository;
    @Autowired
    private TicketFieldValueRepository ticketFieldValueRepository;
    @Autowired
    private TemplateFieldRepository templateFieldRepository;
    @Autowired
    private StatusMasterRepository statusMasterRepository;
    @Autowired
    private WorkItemRequestTypeMappingRepository workItemRequestTypeMappingRepository;
    @Autowired
    private WorkItemEffortTypeMappingRepository workItemEffortTypeMappingRepository;
    @Autowired
    private EffortTypeRepository effortTypeRepository;
    @Autowired
    private WorkItemRepository workItemRepository;
    @Autowired
    private AuditService auditService;
    @Autowired
    private NotificationService notificationService;

    public List<TicketTypeMasterVO> getTicketTypeMasterList() {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            return ticketTypeMasterRepository.findByIsActiveTrue().stream()
                    .map(ticketType -> mapper.toTicketTypeMasterVo(ticketType)).toList();
        } catch (Exception e) {
            log.error("Exception in getTicketTypeMasterList method in TicketService");
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    @Transactional
    public List<TicketApproverVO> createRitmApprovers(RitmApproverRequestVO request) {
        validateRitmApproverRequest(request);
        TicketMaster ritm = findRitmForApproverRequest(request.getRitmId(), request.getCompanyId());
        if (!ticketApproverRepository.findByTicket_TicketIdAndIsActiveTrueOrderByApproverSequenceAsc(request.getRitmId()).isEmpty()) {
            throw new FlickzzDeskException(ALREADY_EXISTS,
                    getDescription(ALREADY_EXISTS.getDescription(), "RITM approvers"));
        }
        List<AgentMaster> targets = resolveRitmApproverTargets(request);
        boolean followSequence = Boolean.TRUE.equals(request.getIsGroupApprover())
                && isRitmApproverSequenceEnabled(request.getApproverConfigId());
        List<TicketApprover> saved = saveRitmApprovers(ritm, request, targets, followSequence);
        List<AgentMaster> notificationTargets = followSequence
                ? saved.stream().filter(approver -> Objects.equals(approver.getApproverSequence(), 1))
                .map(TicketApprover::getApproverAgent).toList()
                : targets;
        notificationService.notifyRitmApproverAssignment(ritm, request.getAssignedBy(),
                request.getIsCreatorAdmin(), notificationTargets, "CREATE");
        recordRitmApproverAudit(ritm, request, CREATE, null, saved);
        return mapper.toRitmApproverVOList(saved);
    }

    private void validateRitmApproverRequest(RitmApproverRequestVO request) {
        if (request == null || request.getRitmId() == null || request.getCompanyId() == null
                || request.getAssignedBy() == null || request.getIsGroupApprover() == null
                || request.getIsCreatorAdmin() == null
                || (Boolean.TRUE.equals(request.getIsGroupApprover())
                ? request.getApproverConfigId() == null || request.getApproverIds() != null
                : request.getApproverConfigId() != null || request.getApproverIds() == null || request.getApproverIds().isEmpty())) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "Invalid RITM approver data"));
        }
        if (request.getReason() != null && request.getReason().length() > 2000) {
            throw new FlickzzDeskException(INVALID_FIELD,
                    getDescription(INVALID_FIELD.getDescription(), "Reason cannot exceed 2000 characters"));
        }
        if (request.getApproverIds() != null && (request.getApproverIds().contains(null)
                || new HashSet<>(request.getApproverIds()).size() != request.getApproverIds().size())) {
            throw new FlickzzDeskException(INVALID_FIELD,
                    getDescription(INVALID_FIELD.getDescription(), "Approver IDs must be unique"));
        }
    }

    private TicketMaster findRitmForApproverRequest(Long ritmId, Long companyId) {
        TicketMaster ritm = ticketMasterRepository.findById(ritmId)
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "RITM with ID " + ritmId)));
        if (ritm.getCompany() == null || !companyId.equals(ritm.getCompany().getCompanyId())) {
            throw new FlickzzDeskException(INVALID_FIELD,
                    getDescription(INVALID_FIELD.getDescription(), "RITM belongs to a different company"));
        }
        return ritm;
    }

    private List<AgentMaster> resolveRitmApproverTargets(RitmApproverRequestVO request) {
        List<AgentMaster> targets;
        if (Boolean.TRUE.equals(request.getIsGroupApprover())) {
            RequestApproverConfig config = requestApproverConfigRepository.findById(request.getApproverConfigId())
                    .filter(value -> Boolean.TRUE.equals(value.getIsActive()))
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Active approver config " + request.getApproverConfigId())));
            if (config.getCompany() == null || !request.getCompanyId().equals(config.getCompany().getCompanyId())) {
                throw new FlickzzDeskException(INVALID_FIELD,
                        getDescription(INVALID_FIELD.getDescription(), "Approver config belongs to a different company"));
            }
            targets = new ArrayList<>();
            requestApproverRepository
                    .findByApproverConfig_ApproverConfigIdAndIsActiveTrueOrderByApproverSequenceAsc(config.getApproverConfigId())
                    .forEach(entry -> targets.add(entry.getAgent()));
        } else {
            targets = request.getApproverIds().stream().map(agentId -> agentMasterRepository.findById(agentId)
                            .filter(agent -> Boolean.TRUE.equals(agent.getIsActive()))
                            .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                    getDescription(DOES_NOT_EXIST.getDescription(), "Active agent with ID " + agentId))))
                    .toList();
        }
        if (targets.isEmpty()) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "At least one active approver is required"));
        }
        for (AgentMaster agent : targets) {
            if (!Boolean.TRUE.equals(agent.getIsActive())) {
                throw new FlickzzDeskException(INVALID_FIELD,
                        getDescription(INVALID_FIELD.getDescription(), "Approver agent is inactive"));
            }
            if (agent.getOrganization() == null || !request.getCompanyId().equals(agent.getOrganization().getCompanyId())) {
                throw new FlickzzDeskException(INVALID_FIELD,
                        getDescription(INVALID_FIELD.getDescription(), "Approver belongs to a different company"));
            }
        }
        return targets;
    }

    private boolean isRitmApproverSequenceEnabled(Long approverConfigId) {
        return requestApproverConfigRepository.findById(approverConfigId)
                .map(config -> Boolean.TRUE.equals(config.getFollowSequence()))
                .orElse(false);
    }

    private List<TicketApprover> saveRitmApprovers(TicketMaster ritm, RitmApproverRequestVO request,
                                                   List<AgentMaster> targets, boolean firstLevelOnly) {
        RequestApproverConfig config = Boolean.TRUE.equals(request.getIsGroupApprover())
                ? requestApproverConfigRepository.findById(request.getApproverConfigId()).orElseThrow() : null;
        Map<Long, Integer> groupSequences = new HashMap<>();
        if (config != null) {
            requestApproverRepository.findByApproverConfig_ApproverConfigIdAndIsActiveTrueOrderByApproverSequenceAsc(config.getApproverConfigId())
                    .forEach(entry -> groupSequences.put(entry.getAgent().getAgentId(), entry.getApproverSequence()));
        }
        List<TicketApprover> approvers = new ArrayList<>();
        List<TicketApproverRemark> remarks = new ArrayList<>();
        for (int index = 0; index < targets.size(); index++) {
            AgentMaster agent = targets.get(index);
            int sequence = config == null ? index + 1 : groupSequences.getOrDefault(agent.getAgentId(), index + 1);
            TicketApprover approver = new TicketApprover();
            approver.setTicket(ritm);
            approver.setIsGroupApprover(Boolean.TRUE.equals(request.getIsGroupApprover()));
            approver.setApproverConfig(config);
            approver.setApproverAgent(agent);
            approver.setApproverSequence(sequence);
            approver.setIsMainApprover(sequence == 1);
            approver.setApprovalStatus(PENDING);
            approver.setCreatedBy(request.getAssignedBy());
            approver.setIsActive(true);
            TicketApproverRemark remark = new TicketApproverRemark();
            remark.setTicketApprover(approver);
            remark.setTicket(ritm);
            remark.setRemarkType(CREATE);
            remark.setRemark(request.getReason());
            remark.setCreatedBy(request.getAssignedBy());
            remarks.add(remark);
            approvers.add(approver);
        }
        List<TicketApprover> savedApprovers = ticketApproverRepository.saveAllAndFlush(approvers);
        ticketApproverRemarkRepository.saveAllAndFlush(remarks);
        remarks.forEach(remark -> remark.getTicketApprover().setRemark(List.of(remark)));
        List<ApprovalMaster> approvals = savedApprovers.stream()
                .filter(approver -> !firstLevelOnly || Objects.equals(approver.getApproverSequence(), 1))
                .map(approver -> ApprovalMaster.builder()
                        .requestId(approver.getTicketApproverId())
                        .requestType(RITM_REQUEST_TYPE)
                        .approvalType(DRAFTED)
                        .description(limitApprovalDescription(request.getReason(), ritm))
                        .approverType(Boolean.TRUE.equals(approver.getIsGroupApprover()) ? "GROUP" : "INDIVIDUAL")
                        .approverLevel(approver.getApproverSequence())
                        .approverUserId(approver.getApproverAgent().getUser().getUserId())
                        .approverOrgId(approver.getApproverAgent().getOrganization().getCompanyId())
                        .status(approver.getApprovalStatus())
                        .mandatory(approver.getIsMainApprover())
                        .approvedOn(approver.getApprovedOn())
                        .createdBy(approver.getCreatedBy())
                        .createdOn(approver.getCreatedOn())
                        .updatedBy(approver.getUpdatedBy())
                        .updatedOn(approver.getUpdatedOn())
                        .build())
                .toList();
        List<ApprovalMaster> savedApprovals = approvalRepository.saveAllAndFlush(approvals);
        for (ApprovalMaster approval : savedApprovals) {
            auditService.recordAudit(SystemAuditRequest.builder().module(RITM_REQUEST_TYPE).area("RITM Approval")
                    .entityName("ApprovalMaster").entityId(approval.getApprovalId()).action(CREATE)
                    .newValue("{\"ritmApproverId\":" + approval.getRequestId()
                            + ",\"approverUserId\":" + approval.getApproverUserId()
                            + ",\"approverLevel\":" + approval.getApproverLevel()
                            + ",\"status\":\"" + approval.getStatus() + "\",\"active\":true}")
                    .userId(request.getAssignedBy()).companyId(ritm.getCompany().getCompanyId())
                    .status(SUCCESS).build());
        }
        return savedApprovers;
    }

    private void recordRitmApproverAudit(TicketMaster ritm, RitmApproverRequestVO request, String action,
                                         String oldValue, List<TicketApprover> approvers) {
        String newValue = ritmApproverSnapshot(approvers);
        String actionDescription = switch (action) {
            case CREATE -> "RITM approvers created";
            case UPDATE -> "RITM approvers updated";
            case DELETE -> "RITM approvers deleted";
            default -> "RITM approvers changed";
        };
        TicketAudit ticketAudit = ticketAuditRepository.saveAndFlush(TicketAudit.builder()
                .ticket(ritm)
                .actionType(action)
                .description(actionDescription)
                .changedBy(request.getAssignedBy())
                .build());
        ticketAuditDetailRepository.saveAndFlush(
                buildAuditDetail(ticketAudit, "APPROVERS", oldValue, newValue));

        auditService.recordAudit(SystemAuditRequest.builder().module(RITM_REQUEST_TYPE).area("RITM Approver")
                .entityName("RitmApprover").entityId(ritm.getTicketId()).action(action)
                .oldValue(oldValue).newValue(newValue)
                .userId(request.getAssignedBy()).companyId(request.getCompanyId()).status(SUCCESS).build());
    }

    private String limitApprovalDescription(String description, TicketMaster ritm) {
        String value = description == null || description.isBlank()
                ? "Approval for RITM " + ritm.getTicketNumber()
                : description;
        return value.length() > 200 ? value.substring(0, 200) : value;
    }

    private String ritmApproverSnapshot(List<TicketApprover> approvers) {
        List<String> snapshot = new ArrayList<>();
        for (int index = 0; index < approvers.size(); index++) {
            TicketApprover approver = approvers.get(index);
            snapshot.add(approver.getApproverAgent().getAgentName());
        }
        return String.join(", ", snapshot);
    }

    private TicketAuditDetail buildAuditDetail(TicketAudit audit, String fieldName, String oldValue, String newValue) {
        return TicketAuditDetail.builder()
                .audit(audit)
                .fieldName(fieldName)
                .oldValue(oldValue)
                .newValue(newValue)
                .build();
    }

    @Transactional
    public TicketMasterVO updateSubtaskStatus(SubtaskStatusUpdateRequestVO request) {
        try {
            validateSubtaskStatusRequest(request);

            TicketMaster subtask = ticketMasterRepository.findById(request.getTicketId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(),
                                    "Subtask with ID " + request.getTicketId())));
            if (subtask.getCompany() == null
                    || !Objects.equals(subtask.getCompany().getCompanyId(), request.getOrgId())) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(),
                                "Subtask does not belong to the provided organization"));
            }
            if (subtask.getTicketReference() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Ticket is not a subtask"));
            }
            if (subtask.getWorkItem() == null
                    || !Objects.equals(subtask.getWorkItem().getItemId(), request.getWorkItemId())) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(),
                                "Work item does not match the subtask"));
            }

            TicketMaster parentRitm = ticketMasterRepository.findById(
                            subtask.getTicketReference().getTicketId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Parent RITM")));
            if (parentRitm.getCompany() == null
                    || !Objects.equals(parentRitm.getCompany().getCompanyId(), request.getOrgId())) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(),
                                "Parent RITM does not belong to the provided organization"));
            }

            StatusMaster status = statusMasterRepository.findById(request.getStatusId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(),
                                    "Status with ID " + request.getStatusId())));
            if (!Boolean.TRUE.equals(status.getIsActive())
                    || status.getCompany() == null || status.getWorkItem() == null
                    || !Objects.equals(status.getCompany().getCompanyId(), request.getOrgId())
                    || !Objects.equals(status.getWorkItem().getItemId(), request.getWorkItemId())) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(),
                                "Status does not belong to the provided organization and work item"));
            }

            String oldStatusCode = subtask.getStatus() != null
                    ? subtask.getStatus().getStatusCode() : null;
            subtask.setStatus(status);
            subtask.setUpdatedBy(request.getUpdatedBy());
            subtask.setIsUpdaterAdmin(request.getIsUpdaterAdmin());
            TicketMaster savedSubtask = ticketMasterRepository.saveAndFlush(subtask);

            TicketAudit ticketAudit = ticketAuditRepository.saveAndFlush(TicketAudit.builder()
                    .ticket(savedSubtask)
                    .actionType("SUBTASK_STATUS_UPDATE")
                    .description("Subtask status updated")
                    .changedBy(request.getUpdatedBy())
                    .build());
            List<TicketAuditDetail> auditDetails = List.of(
                    buildAuditDetail(ticketAudit, "STATUS", oldStatusCode, status.getStatusCode()),
                    buildAuditDetail(ticketAudit, "REMARKS", null, request.getRemarks()));
            ticketAuditDetailRepository.saveAllAndFlush(auditDetails);

            List<TicketClosureApprovalConfigVO> approvalWorkflows =
                    ticketClosureApprovalConfigService.list(request.getWorkItemId(), request.getOrgId());
            approvalWorkflows.stream()
                    .filter(config -> Boolean.TRUE.equals(config.getIsApprovalRequired())
                            && Objects.equals(config.getApprovalPendingStatusId(), request.getStatusId()))
                    .findFirst()
                    .ifPresent(config -> createSubtaskApproval(savedSubtask, parentRitm, request));

            notificationService.notifyRitmSubtaskStatusUpdated(parentRitm, savedSubtask,
                    request.getUpdatedBy(), request.getIsUpdaterAdmin());
            return mapper.toRitmMasterVo(savedSubtask);
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Failed to update subtask status", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    private void validateSubtaskStatusRequest(SubtaskStatusUpdateRequestVO request) {
        if (request == null || request.getTicketId() == null || request.getTicketId() <= 0
                || request.getStatusId() == null || request.getStatusId() <= 0
                || request.getWorkItemId() == null || request.getWorkItemId() <= 0
                || request.getUpdatedBy() == null || request.getUpdatedBy() <= 0
                || request.getIsUpdaterAdmin() == null
                || request.getOrgId() == null || request.getOrgId() <= 0
                || request.getRemarks() == null || request.getRemarks().length() > 4000) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(),
                            "Invalid subtask status update data"));
        }
    }

    private void createSubtaskApproval(TicketMaster subtask, TicketMaster parentRitm,
                                       SubtaskStatusUpdateRequestVO request) {
        AgentMaster approverAgent = parentRitm.getAssignedTo();
        if (approverAgent == null || approverAgent.getUser() == null
                || approverAgent.getOrganization() == null) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(),
                            "Parent RITM must have an assigned agent to approve the subtask"));
        }
        boolean alreadyPending = ticketApproverRepository
                .findByTicket_TicketIdAndIsActiveTrueOrderByApproverSequenceAsc(subtask.getTicketId())
                .stream()
                .anyMatch(approver -> Objects.equals(
                        approver.getApproverAgent().getAgentId(), approverAgent.getAgentId()));
        if (alreadyPending) {
            return;
        }

        TicketApprover approver = new TicketApprover();
        approver.setTicket(subtask);
        approver.setIsGroupApprover(false);
        approver.setApproverAgent(approverAgent);
        approver.setApproverSequence(1);
        approver.setIsMainApprover(true);
        approver.setApprovalStatus(PENDING);
        approver.setCreatedBy(request.getUpdatedBy());
        approver.setIsActive(true);
        TicketApprover savedApprover = ticketApproverRepository.saveAndFlush(approver);

        TicketApproverRemark remark = new TicketApproverRemark();
        remark.setTicketApprover(savedApprover);
        remark.setTicket(subtask);
        remark.setRemarkType(SUBTASK_CLOSURE_APPROVAL);
        remark.setRemark(request.getRemarks());
        remark.setCreatedBy(request.getUpdatedBy());
        ticketApproverRemarkRepository.saveAndFlush(remark);

        ApprovalMaster approval = ApprovalMaster.builder()
                .requestId(savedApprover.getTicketApproverId())
                .requestType(subtask.getWorkItem().getCode())
                .approvalType(DRAFTED)
                .description("Approval for subtask " + subtask.getTicketNumber())
                .approverType("INDIVIDUAL")
                .approverLevel(1)
                .approverUserId(approverAgent.getUser().getUserId())
                .approverOrgId(approverAgent.getOrganization().getCompanyId())
                .status(PENDING)
                .mandatory(true)
                .active(true)
                .createdBy(request.getUpdatedBy())
                .createdOn(LocalDateTime.now())
                .build();
        approvalRepository.saveAndFlush(approval);

    }

    private StringBuilder appendJsonString(StringBuilder json, String value) {
        if (value == null) {
            return json.append("null");
        }
        json.append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                case '\b' -> json.append("\\b");
                case '\f' -> json.append("\\f");
                case '\n' -> json.append("\\n");
                case '\r' -> json.append("\\r");
                case '\t' -> json.append("\\t");
                default -> {
                    if (character < 0x20) {
                        json.append(String.format("\\u%04x", (int) character));
                    } else {
                        json.append(character);
                    }
                }
            }
        }
        return json.append('"');
    }

    @Transactional
    public List<TicketApproverVO> updateRitmApprovers(RitmApproverRequestVO request) {
        validateRitmApproverRequest(request);
        TicketMaster ritm = findRitmForApproverRequest(request.getRitmId(), request.getCompanyId());
        List<TicketApprover> current = ticketApproverRepository
                .findByTicket_TicketIdAndIsActiveTrueOrderByApproverSequenceAsc(request.getRitmId());
        if (current.isEmpty()) {
            throw new FlickzzDeskException(DOES_NOT_EXIST,
                    getDescription(DOES_NOT_EXIST.getDescription(), "RITM approvers for RITM " + request.getRitmId()));
        }
        List<AgentMaster> targets = resolveRitmApproverTargets(request);
        Set<Long> affectedAgentIds = new LinkedHashSet<>();
        current.forEach(approver -> affectedAgentIds.add(approver.getApproverAgent().getAgentId()));
        targets.forEach(agent -> affectedAgentIds.add(agent.getAgentId()));
        String oldValue = ritmApproverSnapshot(current);
        current.forEach(approver -> approver.setIsActive(false));
        ticketApproverRepository.saveAll(current);
        List<Long> currentApproverIds = current.stream()
                .map(TicketApprover::getTicketApproverId)
                .toList();
        List<ApprovalMaster> currentApprovals = approvalRepository
                .findByRequestTypeAndRequestIdIn(RITM_REQUEST_TYPE, currentApproverIds);
        LocalDateTime updatedOn = LocalDateTime.now();
        currentApprovals.forEach(approval -> {
            approval.setActive(false);
            approval.setUpdatedBy(request.getAssignedBy());
            approval.setUpdatedOn(updatedOn);
        });
        approvalRepository.saveAll(currentApprovals);
        List<TicketApprover> saved = saveRitmApprovers(ritm, request, targets, false);
        notificationService.notifyRitmApproverAssignment(ritm, request.getAssignedBy(),
                request.getIsCreatorAdmin(), findAgents(affectedAgentIds), "UPDATE");
        recordRitmApproverAudit(ritm, request, UPDATE, oldValue, saved);
        return mapper.toRitmApproverVOList(saved);
    }

    private List<AgentMaster> findAgents(Set<Long> agentIds) {
        List<AgentMaster> agents = new ArrayList<>();
        for (Long agentId : agentIds) {
            Optional<AgentMaster> agent = agentMasterRepository.findById(agentId);
            agent.ifPresent(agents::add);
        }
        return agents;
    }

    @Transactional(readOnly = true)
    public List<TicketApproverVO> getRitmApprovers(Long ritmId, Long companyId) {
        TicketMaster ritm = findRitmForApproverRequest(ritmId, companyId);
        return mapper.toRitmApproverVOList(ticketApproverRepository
                .findByTicket_TicketIdAndIsActiveTrueOrderByApproverSequenceAsc(ritm.getTicketId()));
    }

    @Transactional(readOnly = true)
    public TicketApproverVO getRitmApproverById(Long ritmApproverId) {
        if (ritmApproverId == null) {
            throw new FlickzzDeskException(INVALID_FIELD,
                    getDescription(INVALID_FIELD.getDescription(), "RITM approver ID"));
        }

        TicketApprover approver = ticketApproverRepository.findById(ritmApproverId)
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "RITM approver")));
        TicketMaster ritm = ticketMasterRepository.findById(approver.getTicket().getTicketId())
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), RITM_REQUEST_TYPE)));

        List<TicketTemplateDetailVO> templateDetails = ritm.getFieldValues() == null ? null : ritm.getFieldValues().stream()
                .filter(value -> (Boolean.TRUE.equals(value.getIsActive())))
                .map(value -> TicketTemplateDetailVO.builder()
                        .fieldId(value.getTemplateField().getFieldId())
                        .fieldName(value.getTemplateField().getFieldName())
                        .showInInfoPage(value.getTemplateField().getShowInInfoPage())
                        .value(value.getFieldValue())
                        .build())
                .toList();

        TicketApproverVO response = mapper.toRitmApproverVO(approver);
        response.setTemplateDetails(templateDetails);
        return response;
    }

    @Transactional
    public void deleteRitmApprovers(Long ritmId, Long companyId, Long deletedBy, Boolean isDeleterAdmin) {
        if (ritmId == null || companyId == null || deletedBy == null || isDeleterAdmin == null) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "RITM ID, company, assigned by and admin flag are required"));
        }
        TicketMaster ritm = findRitmForApproverRequest(ritmId, companyId);
        List<TicketApprover> current = ticketApproverRepository
                .findByTicket_TicketIdAndIsActiveTrueOrderByApproverSequenceAsc(ritmId);
        if (current.isEmpty()) {
            throw new FlickzzDeskException(DOES_NOT_EXIST,
                    getDescription(DOES_NOT_EXIST.getDescription(), "RITM approvers for RITM " + ritmId));
        }
        RitmApproverRequestVO request = new RitmApproverRequestVO(ritmId, companyId, null, deletedBy,
                false, null, List.of(), isDeleterAdmin);
        String oldValue = ritmApproverSnapshot(current);
        current.forEach(approver -> approver.setIsActive(false));
        ticketApproverRepository.saveAll(current);
        List<Long> currentApproverIds = current.stream()
                .map(TicketApprover::getTicketApproverId)
                .toList();
        List<ApprovalMaster> currentApprovals = approvalRepository
                .findByRequestTypeAndRequestIdIn(RITM_REQUEST_TYPE, currentApproverIds);
        LocalDateTime updatedOn = LocalDateTime.now();
        currentApprovals.forEach(approval -> {
            approval.setActive(false);
            approval.setUpdatedBy(deletedBy);
            approval.setUpdatedOn(updatedOn);
        });
        approvalRepository.saveAll(currentApprovals);
        List<AgentMaster> affected = new ArrayList<>();
        for (TicketApprover approver : current) {
            affected.add(approver.getApproverAgent());
        }
        notificationService.notifyRitmApproverAssignment(ritm, request.getAssignedBy(),
                request.getIsCreatorAdmin(), affected, "DELETE");
        recordRitmApproverAudit(ritm, request, DELETE, oldValue, List.of());
    }

    @Transactional
    public List<RequestTypeMasterVO> createRitmRequestTypes(List<RitmRequestTypeRequestVO> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "At least one RITM request type is required"));
        }

        List<RequestTypeMasterVO> response = new ArrayList<>();
        for (RitmRequestTypeRequestVO request : requests) {
            try {
                validateRequestTypeRequest(request);
                CompanyMaster company = companyMasterRepository.findByCompanyIdAndIsActiveTrue(request.getCompanyId())
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "Company with ID " + request.getCompanyId())));

                RequestTypeMaster requestType = requestTypeRepository
                        .findByRequestTypeNameAndCompany_CompanyId(request.getRequestTypeName().trim(), request.getCompanyId())
                        .orElse(null);
                if (requestType != null && Boolean.TRUE.equals(requestType.getIsActive())) {
                    throw new FlickzzDeskException(ALREADY_EXISTS,
                            getDescription(ALREADY_EXISTS.getDescription(), "RITM request type"));
                }
                if (requestType == null) {
                    requestType = RequestTypeMaster.builder().requestTypeName(request.getRequestTypeName().trim())
                            .company(company).createdBy(request.getCreatedBy())
                            .isCreatorAdmin(Boolean.TRUE.equals(request.getIsCreatedByAdmin())).isActive(true)
                            .isUpdaterAdmin(false).createdAt(LocalDateTime.now()).build();
                } else {
                    requestType.setIsActive(true);
                    requestType.setUpdatedBy(request.getCreatedBy());
                    requestType.setIsUpdaterAdmin(Boolean.TRUE.equals(request.getIsCreatedByAdmin()));
                    requestType.setUpdatedAt(LocalDateTime.now());
                }
                requestType.setCreatedAt(requestType.getCreatedAt() == null ? LocalDateTime.now() : requestType.getCreatedAt());
                RequestTypeMaster saved = requestTypeRepository.saveAndFlush(requestType);
                recordRequestTypeAudit(saved, CREATE, null, request.getCreatedBy(), request.getIsCreatedByAdmin(), SUCCESS, null);
                response.add(mapper.toRequestTypeMasterVO(saved));
            } catch (FlickzzDeskException e) {
                recordRequestTypeAudit(null, CREATE, null, request != null ? request.getCreatedBy() : null,
                        request != null ? request.getIsCreatedByAdmin() : null, FAILED, e.getDescription());
                throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
            } catch (Exception e) {
                recordRequestTypeAudit(null, CREATE, null, request != null ? request.getCreatedBy() : null,
                        request != null ? request.getIsCreatedByAdmin() : null, FAILED, e.getMessage());
                log.error("Exception in createRitmRequestTypes method", e);
                throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
            }
        }
        return response;
    }

    private void validateRequestTypeRequest(RitmRequestTypeRequestVO request) {
        if (request == null || request.getCompanyId() == null || request.getCreatedBy() == null
                || request.getIsCreatedByAdmin() == null || request.getRequestTypeName() == null
                || request.getRequestTypeName().isBlank()) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "RITM request type data is invalid"));
        }
    }

    private void recordRequestTypeAudit(RequestTypeMaster requestType, String action, String oldValue,
                                        Long userId, Boolean isAdmin, String status, String errorMessage) {
        auditService.recordAudit(mapper.toSystemAuditRequest(RITM_REQUEST_TYPE, "Request Type", "RequestTypeMaster",
                requestType != null ? requestType.getRequestTypeId() : null, action,
                requestType != null ? "{\"requestType\":\"" + requestType.getRequestTypeName()
                        + "\",\"isActive\":" + requestType.getIsActive() + "}" : null,
                oldValue, null, userId, null,
                requestType != null && requestType.getCompany() != null ? requestType.getCompany().getCompanyId() : null,
                status, errorMessage));
    }

    @Transactional
    public void deleteRitmRequestType(Long requestTypeId, Long deletedBy, Boolean isDeletedByAdmin) {
        RequestTypeMaster requestType = requestTypeRepository.findById(requestTypeId)
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "RITM request type with ID " + requestTypeId)));
        String oldValue = "{\"requestType\":\"" + requestType.getRequestTypeName() + "\",\"isActive\":"
                + requestType.getIsActive() + "}";
        requestTypeRepository.delete(requestType);
        recordRequestTypeAudit(requestType, DELETE, oldValue, deletedBy, isDeletedByAdmin, SUCCESS, null);
    }

    @Transactional(readOnly = true)
    public List<RequestTypeMasterVO> getRitmRequestTypes(Long companyId) {
        return mapper.toRequestTypeMasterVOList(
                requestTypeRepository.findByCompany_CompanyIdAndIsActiveTrueOrderByRequestTypeNameAsc(companyId));
    }

    @Transactional(readOnly = true)
    public List<RequestTypeMasterVO> getWorkItemRequestTypes(Long workItemId, Long orgId) {
        if (workItemId == null && orgId == null) {
            throw invalidRequest("Work item ID and organization ID are required");
        }

        WorkItem workItem = workItemRepository.findByItemIdAndCompany_CompanyId(workItemId, orgId)
                .orElseThrow(() -> notFound("Active work item with ID " + workItemId));
        List<RequestTypeMaster> requestTypes = workItemRequestTypeMappingRepository
                .findByCompany_CompanyIdAndWorkItem_ItemIdAndIsActiveTrueAndRequestType_IsActiveTrueOrderByRequestType_RequestTypeNameAsc(
                        workItem.getCompany().getCompanyId(), workItem.getItemId())
                .stream()
                .map(WorkItemRequestTypeMapping::getRequestType)
                .toList();
        return mapper.toRequestTypeMasterVOList(requestTypes);
    }

    private FlickzzDeskException invalidRequest(String message) {
        return new FlickzzDeskException(INVALID_REQUEST,
                getDescription(INVALID_REQUEST.getDescription(), message));
    }

    private FlickzzDeskException notFound(String message) {
        return new FlickzzDeskException(DOES_NOT_EXIST,
                getDescription(DOES_NOT_EXIST.getDescription(), message));
    }

    @Transactional
    public TicketMasterVO createRitm(RitmRequestVO ritmVO, List<MultipartFile> files) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            if (ritmVO == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM request data is required"));
            }

            if (ritmVO.getOrgId() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Organization ID is required"));
            }

            CompanyMaster company = companyMasterRepository.findByCompanyIdAndIsActiveTrue(ritmVO.getOrgId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Company with ID " + ritmVO.getOrgId())));

            WorkItem currentWorkItem = workItemRepository.findByItemIdAndCompany_CompanyId(ritmVO.getWorkItemId(), ritmVO.getOrgId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Work item with ID " + ritmVO.getWorkItemId())));

            boolean isRitmSubtask = !currentWorkItem.getIsParent();
            TicketMaster parentRitm = null;
            if (isRitmSubtask) {
                if (ritmVO.getParentRitmId() == null) {
                    throw new FlickzzDeskException(INVALID_REQUEST,
                            getDescription(INVALID_REQUEST.getDescription(), "Parent RITM ID is required for an RITM subtask"));
                }
                parentRitm = ticketMasterRepository.findById(ritmVO.getParentRitmId())
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "Parent RITM with ID " + ritmVO.getParentRitmId())));
                if (!Objects.equals(parentRitm.getCompany().getCompanyId(), ritmVO.getOrgId())) {
                    throw new FlickzzDeskException(INVALID_REQUEST,
                            getDescription(INVALID_REQUEST.getDescription(), "Parent RITM belongs to a different organization"));
                }
            }

            Long openedById = ritmVO.getOpenedBy() != null ? ritmVO.getOpenedBy() : ritmVO.getCreatedBy();
            if (openedById == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Opened by is required"));
            }
            AgentMaster openedBy = agentMasterRepository.findById(openedById)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Agent with ID " + openedById)));

            Long requestedForId = ritmVO.getRequestedFor();
            if (requestedForId == null && parentRitm != null && parentRitm.getRequestedFor() != null) {
                requestedForId = parentRitm.getRequestedFor().getAgentId();
            }
            Long resolvedRequestedForId = requestedForId;
            if (resolvedRequestedForId == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Requested for is required"));
            }
            AgentMaster requestedFor = agentMasterRepository.findById(resolvedRequestedForId)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Agent with ID " + resolvedRequestedForId)));

            Long supportGroupId = ritmVO.getAssignmentGroup() != null ? ritmVO.getAssignmentGroup() : ritmVO.getSupportGroup();
            if (supportGroupId == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Support group is required"));
            }
            BPSupportGroup supportGroup = supportGroupRepository.findById(supportGroupId)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Support group with ID " + supportGroupId)));

            if (ritmVO.getCategory() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Category is required"));
            }
            BPCategory category = categoryRepository.findByCategoryIdAndIsActive(ritmVO.getCategory(), true)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Category with ID " + ritmVO.getCategory())));

            if (ritmVO.getSubCategory() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Sub category is required"));
            }
            BPSubCategory subCategory = subCategoryRepository.findBySubCategoryIdAndIsActive(ritmVO.getSubCategory(), true)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Sub category with ID " + ritmVO.getSubCategory())));

            if (ritmVO.getPriority() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Priority is required"));
            }
            BPPriority priority = priorityRepository.findByPriorityIdAndIsActive(ritmVO.getPriority(), true)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Priority with ID " + ritmVO.getPriority())));

            TicketCreationContext ticketContext = resolveTicketCreationContext(ritmVO, company, parentRitm, isRitmSubtask);
            RequestTypeMaster requestType = ticketContext.requestType();
            WorkItem workItem = ticketContext.workItem();

            String ticketNumber = generateFreshRitmNumber(ritmVO.getOrgId(), workItem.getCode(), ritmVO.getRitmNumber());
            AgentMaster assignedTo = ritmVO.getAssignedTo() == null ? null : agentMasterRepository.findById(ritmVO.getAssignedTo())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Agent with ID " + ritmVO.getAssignedTo())));
            Long createdBy = ritmVO.getCreatedBy() != null ? ritmVO.getCreatedBy() : openedById;
            Long updatedBy = ritmVO.getUpdatedBy() != null ? ritmVO.getUpdatedBy() : createdBy;
            StatusMaster status = statusMasterRepository
                    .findFirstByCompany_CompanyIdAndWorkItem_ItemIdAndIsActiveTrueOrderBySequenceNoAsc(
                            ritmVO.getOrgId(), workItem.getItemId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(),
                                    "No active status found for work item " + workItem.getCode()
                                            + " in org " + ritmVO.getOrgId())));
            LocalDateTime customerResolutionDate = calculateCustomerResolutionDate(priority.getPriorityId(), LocalDateTime.now());

            TicketMaster ritm = TicketMaster.builder()
                    .ticketNumber(ticketNumber)
                    .company(company)
                    .requestedBy(openedBy)
                    .requestedFor(requestedFor)
                    .assignedTo(assignedTo)
                    .category(category)
                    .subCategory(subCategory)
                    .supportGroup(supportGroup)
                    .requestType(requestType)
                    .priority(priority)
                    .workItem(workItem)
                    .status(status)
                    .ticketReference(parentRitm)
                    .requestedAt(LocalDateTime.now())
                    .customerResolutionDate(customerResolutionDate != null ? customerResolutionDate : ritmVO.getCustomerResolution())
                    .dueDate(ritmVO.getDueDate())
                    .resolvedAt(ritmVO.getResolvedAt())
                    .closedAt(ritmVO.getClosedAt())
                    .cancelledAt(ritmVO.getCancelledAt())
                    .actionReason(ritmVO.getActionReason())
                    .isActive(true)
                    .createdBy(createdBy)
                    .updatedBy(updatedBy)
                    .isCreatorAdmin(Boolean.TRUE.equals(ritmVO.getIsCreatorAdmin()))
                    .isUpdaterAdmin(Boolean.TRUE.equals(ritmVO.getIsUpdaterAdmin()))
                    .build();

            TicketMaster savedRitm = ticketMasterRepository.saveAndFlush(ritm);

            List<TicketAttachment> attachmentEntities = saveRitmFiles(savedRitm, files, createdBy);
            if (!attachmentEntities.isEmpty()) {
                ticketAttachmentRepository.saveAllAndFlush(attachmentEntities);
            }

            List<TicketWatchlist> watchlistEntries = new ArrayList<>();
            Set<Long> uniqueWatchAgents = new LinkedHashSet<>();
            if (ritmVO.getWatchList() != null) {
                uniqueWatchAgents.addAll(ritmVO.getWatchList());
            }
            for (Long agentId : uniqueWatchAgents) {
                if (agentId == null) {
                    continue;
                }
                AgentMaster watchAgent = agentMasterRepository.findById(agentId)
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "Watchlist agent with ID " + agentId)));
                watchlistEntries.add(TicketWatchlist.builder()
                        .ticket(savedRitm)
                        .watchedBy(watchAgent)
                        .isActive(true)
                        .build());
            }
            if (!watchlistEntries.isEmpty()) {
                ticketWatchlistRepository.saveAllAndFlush(watchlistEntries);
            }
            saveTemplateDetails(savedRitm, ritmVO, createdBy);

            TicketAudit ticketAudit = ticketAuditRepository.saveAndFlush(TicketAudit.builder()
                    .ticket(savedRitm)
                    .actionType("CREATE")
                    .description(workItem.getCode() + " created successfully")
                    .changedBy(createdBy)
                    .build());

            if (parentRitm != null) {
                ticketAuditDetailRepository.saveAndFlush(buildAuditDetail(ticketAudit, "PARENT_RITM_NUMBER", null,
                        parentRitm.getTicketNumber()));

                TicketAudit subtaskAudit = ticketAuditRepository.saveAndFlush(TicketAudit.builder()
                        .ticket(parentRitm)
                        .actionType("SUBTASK_CREATE")
                        .description("Subtask " + savedRitm.getTicketNumber() + " created")
                        .changedBy(createdBy)
                        .build());
                ticketAuditDetailRepository.saveAndFlush(buildAuditDetail(subtaskAudit, "SUBTASK_CREATED", null,
                        savedRitm.getTicketNumber()));
            }

            recordSystemAudit("RitmMaster", savedRitm.getTicketId(), CREATE, null,
                    savedRitm.getTicketNumber(), createdBy, company.getCompanyId(), SUCCESS, null);

            createNotificationEntries(savedRitm, supportGroup, createdBy, openedBy, uniqueWatchAgents);

            log.info(generateLog(EXIT, this.getClass().getName()));

            savedRitm.setAttachment(attachmentEntities);
            savedRitm.setWatchlist(watchlistEntries);
            return mapper.toRitmMasterVo(savedRitm);
        } catch (FlickzzDeskException e) {
            recordSystemAudit("RitmMaster", ritmVO != null ? ritmVO.getRitmId() : null, CREATE, null,
                    null, ritmVO != null ? ritmVO.getCreatedBy() : null,
                    ritmVO != null ? ritmVO.getOrgId() : null, FAILED, e.getDescription());
            throw new FlickzzDeskException(e.getErrorCode(), e.getDescription());
        } catch (Exception e) {
            recordSystemAudit("RitmMaster", ritmVO != null ? ritmVO.getRitmId() : null, CREATE, null,
                    null, ritmVO != null ? ritmVO.getCreatedBy() : null,
                    ritmVO != null ? ritmVO.getOrgId() : null, FAILED, e.getMessage());
            log.error("Exception in createRitm method in RitmService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    private TicketCreationContext resolveTicketCreationContext(RitmRequestVO request, CompanyMaster company,
                                                               TicketMaster parentTicket, boolean isSubtask) {
        Long companyId = company.getCompanyId();
        List<WorkItemRequestTypeMapping> activeMappings = workItemRequestTypeMappingRepository
                .findByCompany_CompanyIdAndIsActiveTrueOrderByMappingIdAsc(companyId).stream()
                .filter(mapping -> mapping.getRequestType() != null
                        && Boolean.TRUE.equals(mapping.getRequestType().getIsActive())
                        && mapping.getWorkItem() != null
                        && Boolean.TRUE.equals(mapping.getWorkItem().getIsActive()))
                .toList();

        String selector = request.getWorkItemCode() != null && !request.getWorkItemCode().isBlank()
                ? request.getWorkItemCode().trim()
                : request.getRequestType() != null ? request.getRequestType().trim() : null;
        RequestTypeMaster requestType = request.getRequestTypeId() == null
                ? null
                : requestTypeRepository.findByRequestTypeIdAndCompany_CompanyIdAndIsActiveTrue(
                        request.getRequestTypeId(), companyId)
                .orElseThrow(() -> notFound("Active request type with ID " + request.getRequestTypeId()
                        + " in org " + companyId));

        if (request.getRequestTypeId() == null && selector != null) {
            requestType = requestTypeRepository.findByRequestTypeNameAndCompany_CompanyId(selector, companyId)
                    .filter(type -> Boolean.TRUE.equals(type.getIsActive()))
                    .orElse(null);
        }

        WorkItem workItem = null;
        if (request.getWorkItemId() != null) {
            workItem = workItemRepository.findByItemIdAndCompany_CompanyId(request.getWorkItemId(), companyId)
                    .filter(item -> Boolean.TRUE.equals(item.getIsActive()))
                    .orElseThrow(() -> notFound("Active work item with ID " + request.getWorkItemId()
                            + " in org " + companyId));
        } else if (isSubtask && parentTicket != null) {
            workItem = parentTicket.getWorkItem();
        } else if (selector != null) {
            workItem = workItemRepository.findByCodeAndCompany_CompanyIdAndIsActiveTrue(selector, companyId)
                    .orElse(null);
        }

        if (workItem == null && requestType != null) {
            Long resolvedRequestTypeId = requestType.getRequestTypeId();
            List<WorkItem> matchingItems = activeMappings.stream()
                    .filter(mapping -> Objects.equals(mapping.getRequestType().getRequestTypeId(), resolvedRequestTypeId))
                    .map(WorkItemRequestTypeMapping::getWorkItem)
                    .collect(Collectors.toMap(WorkItem::getItemId, Function.identity(), (first, ignored) -> first))
                    .values().stream().toList();
            if (matchingItems.size() == 1) {
                workItem = matchingItems.get(0);
            } else if (matchingItems.size() > 1) {
                throw invalidRequest("Work item is required when the request type is assigned to multiple work items");
            }
        }

        if (workItem == null) {
            throw invalidRequest("An active work item or request type is required");
        }
        if (isSubtask && parentTicket != null
                && !Objects.equals(workItem.getParentItem().getItemId(), parentTicket.getWorkItem().getItemId())) {
            throw invalidRequest("A subtask must use the parent ticket's work item");
        }

        Long resolvedWorkItemId = workItem.getItemId();
        List<WorkItemRequestTypeMapping> itemMappings = activeMappings.stream()
                .filter(mapping -> Objects.equals(mapping.getWorkItem().getItemId(), resolvedWorkItemId))
                .toList();
        if (requestType == null && isSubtask && parentTicket != null) {
            requestType = parentTicket.getRequestType();
        }
        if (requestType == null && selector != null) {
            requestType = itemMappings.stream()
                    .map(WorkItemRequestTypeMapping::getRequestType)
                    .filter(type -> selector.equalsIgnoreCase(type.getRequestTypeName()))
                    .findFirst()
                    .orElse(null);
        }
        if (requestType == null && itemMappings.size() == 1) {
            requestType = itemMappings.get(0).getRequestType();
        }
        if (requestType == null) {
            throw invalidRequest("An active request type is required for work item " + workItem.getCode());
        }

        Long resolvedRequestTypeId = requestType.getRequestTypeId();
        boolean mapped = itemMappings.stream().anyMatch(mapping ->
                Objects.equals(mapping.getRequestType().getRequestTypeId(), resolvedRequestTypeId));
        if (!mapped) {
            throw invalidRequest("Request type " + requestType.getRequestTypeName()
                    + " is not assigned to work item " + workItem.getCode());
        }
        return new TicketCreationContext(workItem, requestType);
    }

    private String generateFreshRitmNumber(Long orgId, String requestType, String providedRitmNumber) {
        if (providedRitmNumber != null && !providedRitmNumber.isBlank()) {
            log.info("Ignoring provided {} number {} and generating a fresh sequence number for org {}",
                    requestType, providedRitmNumber, orgId);
        }

        RequestConfig requestConfig = requestConfigRepository.findByRequestTypeAndCompany_CompanyIdAndIsActiveTrueAndIsEnabledTrue(requestType, orgId)
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "Request config for " + requestType + " in org " + orgId)));

        if (!Boolean.TRUE.equals(requestConfig.getIsActive()) || !Boolean.TRUE.equals(requestConfig.getIsEnabled())) {
            throw new FlickzzDeskException(INACTIVE_ERROR,
                    getDescription(INACTIVE_ERROR.getDescription(), requestType + " request config is disabled"));
        }

        Integer nextRange = requestConfig.getCurrentRange() == null ? requestConfig.getRangeFrom() : requestConfig.getCurrentRange() + 1;
        if (nextRange > requestConfig.getRangeTo() || nextRange < requestConfig.getRangeFrom()) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "No available " + requestType + " number range is left"));
        }

        requestConfig.setCurrentRange(nextRange);
        requestConfigRepository.saveAndFlush(requestConfig);
        return requestConfig.getRequestPrefix() + nextRange;
    }

    public LocalDateTime calculateCustomerResolutionDate(Long priorityId, LocalDateTime startTime) {
        Optional<BPSla> sla = bpSlaRepository
                .findFirstByPriorityPriorityIdAndIsActiveTrueOrderByVersionDesc(priorityId);
        if (sla.isEmpty() || sla.get().getResolutionTime() == null || sla.get().getResolutionTerm() == null) {
            return null;
        }

        long resolutionTime = sla.get().getResolutionTime();
        return switch (Character.toUpperCase(sla.get().getResolutionTerm())) {
            case 'D' -> startTime.plusDays(resolutionTime);
            case 'H' -> startTime.plusHours(resolutionTime);
            case 'M' -> startTime.plusMinutes(resolutionTime);
            default -> throw new FlickzzDeskException(INVALID_FIELD,
                    getDescription(INVALID_FIELD.getDescription(), "Unsupported SLA resolution term"));
        };
    }

    private List<TicketAttachment> saveRitmFiles(TicketMaster savedRitm, List<MultipartFile> files, Long createdBy) throws IOException {
        List<TicketAttachment> attachmentEntities = new ArrayList<>();
        if (files == null || files.isEmpty()) {
            return attachmentEntities;
        }

        Path baseDirectory = Paths.get(ritmAttachmentBasePath, String.valueOf(savedRitm.getTicketId()));
        Files.createDirectories(baseDirectory);

        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }

            String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "attachment";
            String normalizedName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
            Path destination = baseDirectory.resolve(normalizedName);
            file.transferTo(destination);

            String savedPath = destination.toAbsolutePath().toString().replace("\\", "/");
            attachmentEntities.add(TicketAttachment.builder()
                    .ticket(savedRitm)
                    .fileName(normalizedName)
                    .originalFileName(originalName)
                    .mimeType(file.getContentType())
                    .fileSize(file.getSize())
                    .storageType(ritmStorageType)
                    .storagePath(savedPath)
                    .fileHash(savedPath)
                    .isActive(true)
                    .uploadedBy(createdBy)
                    .build());
        }
        return attachmentEntities;
    }

    private void saveTemplateDetails(TicketMaster ritm, RitmRequestVO request, Long actorId) {
        List<TicketFieldValue> existingFieldValues = ticketFieldValueRepository.findAllByTicket_TicketId(ritm.getTicketId());
        if (ritm.getFieldValues() == null) {
            ritm.setFieldValues(new ArrayList<>());
        } else {
            ritm.getFieldValues().clear();
        }
        if (!existingFieldValues.isEmpty()) {
            ticketFieldValueRepository.deleteAll(existingFieldValues);
        }
        ticketFieldValueRepository.flush();
        if (request.getTemplateDetails() == null || request.getTemplateDetails().isEmpty()) {
            return;
        }

        List<TicketFieldValue> fieldValues = new ArrayList<>();
        Set<Long> fieldIds = new HashSet<>();
        for (com.flickzz.desk.vo.request.RitmTemplateDetailVO detail : request.getTemplateDetails()) {
            if (detail == null || detail.getFieldId() == null || !fieldIds.add(detail.getFieldId())) {
                continue;
            }
            TemplateField templateField = templateFieldRepository.findById(detail.getFieldId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Template field with ID " + detail.getFieldId())));
            if (!Boolean.TRUE.equals(templateField.getIsActive())
                    || templateField.getTemplate() == null
                    || templateField.getTemplate().getCompany() == null
                    || !Objects.equals(templateField.getTemplate().getCompany().getCompanyId(),
                    ritm.getCompany().getCompanyId())) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Template field does not belong to the RITM organization"));
            }
            fieldValues.add(TicketFieldValue.builder()
                    .ticket(ritm)
                    .templateField(templateField)
                    .fieldValue(detail.getValue())
                    .isActive(true)
                    .createdBy(actorId)
                    .updatedBy(actorId)
                    .isCreatorAdmin(Boolean.TRUE.equals(request.getIsCreatorAdmin()))
                    .isUpdaterAdmin(Boolean.TRUE.equals(request.getIsUpdaterAdmin()))
                    .build());
        }
        if (!fieldValues.isEmpty()) {
            ticketFieldValueRepository.saveAllAndFlush(fieldValues);
            ritm.getFieldValues().addAll(fieldValues);
        }
    }

    private void recordSystemAudit(String entityName, Long entityId, String action, String oldValue,
                                   String newValue, Long userId, Long companyId, String status,
                                   String errorMessage) {
        auditService.recordAudit(mapper.toSystemAuditRequest(
                RITM_REQUEST_TYPE, RITM_REQUEST_TYPE, entityName, entityId, action, newValue, oldValue,
                null, userId, null, companyId, status, errorMessage));
    }

    private void createNotificationEntries(TicketMaster savedRitm,
                                           BPSupportGroup supportGroup,
                                           Long createdBy,
                                           AgentMaster openedBy,
                                           Set<Long> watchAgents) {
        Set<Long> recipientIds = new LinkedHashSet<>();

        if (supportGroup != null) {
            List<BPSupportGroupManager> managers = supportGroupManagerRepository
                    .findBySupportGroupSupportGroupIdAndIsActive(supportGroup.getSupportGroupId(), true);
            for (BPSupportGroupManager manager : managers) {
                if (manager != null && manager.getAgent() != null && manager.getAgent().getAgentId() != null) {
                    recipientIds.add(manager.getAgent().getAgentId());
                }
            }

            List<BPSupportGroupMember> members = supportGroupMemberRepository
                    .findBySupportGroupSupportGroupIdAndIsActive(supportGroup.getSupportGroupId(), true);
            for (BPSupportGroupMember member : members) {
                if (member != null && member.getAgent() != null && member.getAgent().getAgentId() != null) {
                    recipientIds.add(member.getAgent().getAgentId());
                }
            }
        }

        if (watchAgents != null) {
            recipientIds.addAll(watchAgents);
        }

        if (recipientIds.isEmpty()) {
            return;
        }

        List<AgentMaster> recipients = new ArrayList<>();
        for (Long recipientId : recipientIds) {
            if (recipientId == null) {
                continue;
            }
            AgentMaster recipient = agentMasterRepository.findById(recipientId).orElse(null);
            if (recipient != null) recipients.add(recipient);
        }
        notificationService.notifyRitmCreated(savedRitm, createdBy, openedBy, recipients);
    }

    @Transactional
    public TicketMasterVO updateRitm(RitmRequestVO request, List<MultipartFile> files) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            if (request == null || request.getRitmId() == null || request.getRitmId() <= 0) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM ID is required and must be valid"));
            }

            TicketMaster ritm = ticketMasterRepository.findById(request.getRitmId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "RITM with ID " + request.getRitmId())));

            Long companyId = ritm.getCompany() != null ? ritm.getCompany().getCompanyId() : null;
            if (request.getOrgId() != null && !Objects.equals(companyId, request.getOrgId())) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM does not belong to the provided organization"));
            }

            Long actorId = request.getUpdatedBy() != null ? request.getUpdatedBy()
                    : request.getCreatedBy() != null ? request.getCreatedBy()
                    : request.getOpenedBy();
            if (actorId == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Updated by is required"));
            }

            TicketAudit audit = ticketAuditRepository.saveAndFlush(TicketAudit.builder()
                    .ticket(ritm)
                    .actionType("UPDATE")
                    .description("RITM details updated")
                    .changedBy(actorId)
                    .build());
            List<TicketAuditDetail> details = new ArrayList<>();

            if (request.getRequestTypeId() != null) {
                RequestTypeMaster requestType = requestTypeRepository.findById(request.getRequestTypeId())
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(),
                                        "Request type with ID " + request.getRequestTypeId())));
                if (requestType.getCompany() == null
                        || !Objects.equals(requestType.getCompany().getCompanyId(), companyId)) {
                    throw new FlickzzDeskException(INVALID_REQUEST,
                            getDescription(INVALID_REQUEST.getDescription(),
                                    "Request type does not belong to the RITM organization"));
                }
                if (!Objects.equals(idOf(ritm.getRequestType()), requestType.getRequestTypeId())) {
                    details.add(buildAuditDetail(audit, "REQUEST_TYPE",
                            ritm.getRequestType() != null ? ritm.getRequestType().getRequestTypeName() : null,
                            requestType.getRequestTypeName()));
                    ritm.setRequestType(requestType);
                }
            }

            if (request.getOpenedBy() != null) {
                AgentMaster requestedBy = findAgent(request.getOpenedBy(), "Opened by");
                if (!Objects.equals(idOf(ritm.getRequestedBy()), requestedBy.getAgentId())) {
                    details.add(buildAuditDetail(audit, "REQUESTED_BY", ritm.getRequestedBy() != null ? ritm.getRequestedBy().getAgentName() : null,
                            requestedBy.getAgentName()));
                    ritm.setRequestedBy(requestedBy);
                }
            }
            if (request.getRequestedFor() != null) {
                AgentMaster requestedFor = findAgent(request.getRequestedFor(), "Requested for");
                if (!Objects.equals(idOf(ritm.getRequestedFor()), requestedFor.getAgentId())) {
                    details.add(buildAuditDetail(audit, "REQUESTED_FOR",
                            ritm.getRequestedFor() != null ? ritm.getRequestedFor().getAgentName() : null,
                            requestedFor.getAgentName()));
                    ritm.setRequestedFor(requestedFor);
                }
            }
            if (request.getCategory() != null) {
                BPCategory category = categoryRepository.findByCategoryIdAndIsActive(request.getCategory(), true)
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "Category with ID " + request.getCategory())));
                if (!Objects.equals(idOf(ritm.getCategory()), category.getCategoryId())) {
                    details.add(buildAuditDetail(audit, "CATEGORY_ID", ritm.getCategory() != null ? ritm.getCategory().getCategoryName() : null,
                            category.getCategoryName()));
                    ritm.setCategory(category);
                }
            }
            if (request.getSubCategory() != null) {
                BPSubCategory subCategory = subCategoryRepository.findBySubCategoryIdAndIsActive(request.getSubCategory(), true)
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "Sub category with ID " + request.getSubCategory())));
                if (!Objects.equals(idOf(ritm.getSubCategory()), subCategory.getSubCategoryId())) {
                    details.add(buildAuditDetail(audit, "SUB_CATEGORY_ID", ritm.getSubCategory() != null ? ritm.getSubCategory().getSubCategoryName() : null,
                            subCategory.getSubCategoryName()));
                    stringValue(subCategory.getSubCategoryId());
                    ritm.setSubCategory(subCategory);
                }
            }
            if (request.getPriority() != null) {
                BPPriority priority = priorityRepository.findByPriorityIdAndIsActive(request.getPriority(), true)
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "Priority with ID " + request.getPriority())));
                if (!Objects.equals(idOf(ritm.getPriority()), priority.getPriorityId())) {
                    details.add(buildAuditDetail(audit, "PRIORITY_ID", ritm.getPriority() != null ? ritm.getPriority().getCode() : null,
                            priority.getCode()));
                    ritm.setPriority(priority);
                    LocalDateTime customerResolutionDate = calculateCustomerResolutionDate(
                            priority.getPriorityId(), LocalDateTime.now());
                    if (!Objects.equals(ritm.getCustomerResolutionDate(), customerResolutionDate)) {
                        details.add(buildAuditDetail(audit, "CUSTOMER_RESOLUTION_DATE",
                                Objects.toString(ritm.getCustomerResolutionDate(), null),
                                Objects.toString(customerResolutionDate, null)));
                        ritm.setCustomerResolutionDate(customerResolutionDate);
                    }
                }
            }
            Long supportGroupId = request.getAssignmentGroup() != null ? request.getAssignmentGroup() : request.getSupportGroup();
            if (supportGroupId != null) {
                BPSupportGroup supportGroup = supportGroupRepository.findById(supportGroupId)
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "Support group with ID " + supportGroupId)));
                if (!Objects.equals(idOf(ritm.getSupportGroup()), supportGroup.getSupportGroupId())) {
                    details.add(buildAuditDetail(audit, "SUPPORT_GROUP_ID", ritm.getSupportGroup() != null ? ritm.getSupportGroup().getGroupName() : null,
                            supportGroup.getGroupName()));
                    ritm.setSupportGroup(supportGroup);
                }
            }
            if (request.getStatus() != null) {
                StatusMaster status = statusMasterRepository.findById(request.getStatus())
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "RITM status with ID " + request.getStatus())));
                if (status.getCompany() == null || !Objects.equals(status.getCompany().getCompanyId(), companyId)) {
                    throw new FlickzzDeskException(INVALID_REQUEST,
                            getDescription(INVALID_REQUEST.getDescription(), "RITM status does not belong to the RITM organization"));
                }
                if (!Objects.equals(idOf(ritm.getStatus()), status.getStatusId())) {
                    details.add(buildAuditDetail(audit, "STATUS", ritm.getStatus() != null ? ritm.getStatus().getStatusCode() : null,
                            status.getStatusCode()));
                    ritm.setStatus(status);
                }
            }
            if (request.getAssignedTo() != null) {
                AgentMaster assignedTo = findAgent(request.getAssignedTo(), "Assigned to");
                if (!Objects.equals(idOf(ritm.getAssignedTo()), assignedTo.getAgentId())) {
                    details.add(buildAuditDetail(audit, "ASSIGNED_TO", ritm.getAssignedTo() != null ? ritm.getAssignedTo().getAgentName() : null,
                            assignedTo.getAgentName()));
                    ritm.setAssignedTo(assignedTo);
                }
            }
            if (request.getDueDate() != null && !Objects.equals(ritm.getDueDate(), request.getDueDate())) {
                details.add(buildAuditDetail(audit, "DUE_DATE", Objects.toString(ritm.getDueDate(), null),
                        Objects.toString(request.getDueDate(), null)));
                ritm.setDueDate(request.getDueDate());
            }
            if (request.getResolvedAt() != null && !Objects.equals(ritm.getResolvedAt(), request.getResolvedAt())) {
                details.add(buildAuditDetail(audit, "RESOLVED_AT", Objects.toString(ritm.getResolvedAt(), null),
                        Objects.toString(request.getResolvedAt(), null)));
                ritm.setResolvedAt(request.getResolvedAt());
            }
            if (request.getClosedAt() != null && !Objects.equals(ritm.getClosedAt(), request.getClosedAt())) {
                details.add(buildAuditDetail(audit, "CLOSED_AT", Objects.toString(ritm.getClosedAt(), null),
                        Objects.toString(request.getClosedAt(), null)));
                ritm.setClosedAt(request.getClosedAt());
            }
            if (request.getCancelledAt() != null && !Objects.equals(ritm.getCancelledAt(), request.getCancelledAt())) {
                details.add(buildAuditDetail(audit, "CANCELLED_AT", Objects.toString(ritm.getCancelledAt(), null),
                        Objects.toString(request.getCancelledAt(), null)));
                ritm.setCancelledAt(request.getCancelledAt());
            }
            if (request.getActionReason() != null && !Objects.equals(ritm.getActionReason(), request.getActionReason())) {
                details.add(buildAuditDetail(audit, "ACTION_REASON", ritm.getActionReason(), request.getActionReason()));
                ritm.setActionReason(request.getActionReason());
            }

            if (request.getWatchList() != null) {
                Set<Long> requestedWatcherIds = new LinkedHashSet<>(request.getWatchList());
                requestedWatcherIds.remove(null);
                Map<Long, TicketWatchlist> existingWatchersById = new HashMap<>();
                Set<Long> activeWatcherIds = new LinkedHashSet<>();
                if (ritm.getWatchlist() != null) {
                    for (TicketWatchlist watcher : ritm.getWatchlist()) {
                        if (watcher != null && watcher.getWatchedBy() != null
                                && watcher.getWatchedBy().getAgentId() != null) {
                            Long watcherId = watcher.getWatchedBy().getAgentId();
                            existingWatchersById.put(watcherId, watcher);
                            if (Boolean.TRUE.equals(watcher.getIsActive())) {
                                activeWatcherIds.add(watcherId);
                            }
                        }
                    }
                }
                Map<Long, AgentMaster> requestedWatchersById = new LinkedHashMap<>();
                requestedWatcherIds.forEach(watcherId -> {
                    AgentMaster watcher = findAgent(watcherId, "Watchlist agent");
                    requestedWatchersById.put(watcherId, watcher);
                });
                if (!activeWatcherIds.equals(requestedWatcherIds)) {
                    List<String> existingWatcherNames = ritm.getWatchlist() == null ? Collections.emptyList()
                            : ritm.getWatchlist().stream()
                            .filter(Objects::nonNull)
                            .filter(watcher -> Boolean.TRUE.equals(watcher.getIsActive()) && watcher.getWatchedBy() != null)
                            .map(watcher -> watcher.getWatchedBy().getAgentName())
                            .filter(Objects::nonNull)
                            .toList();
                    List<String> requestedWatcherNames = requestedWatchersById.values().stream()
                            .map(AgentMaster::getAgentName)
                            .filter(Objects::nonNull)
                            .toList();
                    details.add(buildAuditDetail(audit, "WATCH_LIST", watchlistAuditValue(existingWatcherNames),
                            watchlistAuditValue(requestedWatcherNames)));

                    if (ritm.getWatchlist() == null) {
                        ritm.setWatchlist(new ArrayList<>());
                    }
                    LocalDateTime watchlistUpdatedAt = LocalDateTime.now();
                    for (TicketWatchlist existingWatcher : existingWatchersById.values()) {
                        Long watcherId = existingWatcher.getWatchedBy().getAgentId();
                        if (requestedWatcherIds.contains(watcherId)) {
                            existingWatcher.setIsActive(true);
                            existingWatcher.setRemovedAt(null);
                        } else if (Boolean.TRUE.equals(existingWatcher.getIsActive())) {
                            existingWatcher.setIsActive(false);
                            existingWatcher.setRemovedAt(watchlistUpdatedAt);
                        }
                    }
                    for (Map.Entry<Long, AgentMaster> requestedWatcher : requestedWatchersById.entrySet()) {
                        if (!existingWatchersById.containsKey(requestedWatcher.getKey())) {
                            ritm.getWatchlist().add(TicketWatchlist.builder().ticket(ritm)
                                    .watchedBy(requestedWatcher.getValue()).isActive(true).build());
                        }
                    }
                }
            }

            boolean updaterAdmin = Boolean.TRUE.equals(request.getIsUpdaterAdmin());
            if (!Objects.equals(ritm.getIsUpdaterAdmin(), updaterAdmin)) {
                details.add(buildAuditDetail(audit, "IS_UPDATER_ADMIN",
                        Objects.toString(ritm.getIsUpdaterAdmin(), null), String.valueOf(updaterAdmin)));
            }
            if (!Objects.equals(ritm.getUpdatedBy(), actorId)) {
                details.add(buildAuditDetail(audit, "UPDATED_BY", ritm.getUpdatedBy() != null ? String.valueOf(ritm.getUpdatedBy()) : null,
                        String.valueOf(actorId)));
            }
            ritm.setUpdatedBy(actorId);
            ritm.setIsUpdaterAdmin(updaterAdmin);
            TicketMaster saved = ticketMasterRepository.saveAndFlush(ritm);
            if (request.getTemplateDetails() != null) {
                addTemplateAuditDetails(audit, details, saved.getTicketId(), request.getTemplateDetails());
                saveTemplateDetails(saved, request, actorId);
            }
            List<TicketAttachment> attachments = saveRitmFiles(saved, files, actorId);
            if (!attachments.isEmpty()) {
                for (TicketAttachment attachment : attachments) {
                    details.add(buildAuditDetail(audit, "ATTACHMENT_ADDED", null, attachment.getOriginalFileName()));
                }
                ticketAttachmentRepository.saveAllAndFlush(attachments);
            }
            if (!details.isEmpty()) {
                ticketAuditDetailRepository.saveAllAndFlush(details);
            }
            notificationService.notifyRitmUpdated(saved, actorId);
            recordSystemAudit("RitmMaster", saved.getTicketId(), UPDATE, null, saved.getTicketNumber(), actorId,
                    companyId, SUCCESS, null);
            log.info(generateLog(EXIT, this.getClass().getName()));
            return mapper.toRitmMasterVo(saved);
        } catch (FlickzzDeskException e) {
            recordSystemAudit("RitmMaster", request != null ? request.getRitmId() : null, UPDATE, null, null,
                    request != null ? request.getUpdatedBy() : null, request != null ? request.getOrgId() : null,
                    FAILED, e.getDescription());
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            recordSystemAudit("RitmMaster", request != null ? request.getRitmId() : null, UPDATE, null, null,
                    request != null ? request.getUpdatedBy() : null, request != null ? request.getOrgId() : null,
                    FAILED, e.getMessage());
            log.error("Exception in updateRitm method in RitmService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    private Long idOf(Object entity) {
        if (entity instanceof AgentMaster agent) return agent.getAgentId();
        if (entity instanceof BPCategory category) return category.getCategoryId();
        if (entity instanceof BPSubCategory subCategory) return subCategory.getSubCategoryId();
        if (entity instanceof BPPriority priority) return priority.getPriorityId();
        if (entity instanceof BPSupportGroup supportGroup) return supportGroup.getSupportGroupId();
        if (entity instanceof StatusMaster status) return status.getStatusId();
        return null;
    }

    private AgentMaster findAgent(Long agentId, String label) {
        return agentMasterRepository.findById(agentId)
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), label + " agent with ID " + agentId)));
    }

    private String stringValue(Long value) {
        return value == null ? null : String.valueOf(value);
    }

    private String watchlistAuditValue(List<String> watchers) {
        return watchers.stream()
                .collect(java.util.stream.Collectors.joining(","));
    }

    private void addTemplateAuditDetails(TicketAudit audit, List<TicketAuditDetail> details, Long ticketId,
                                         List<RitmTemplateDetailVO> requestedDetails) {
        Map<Long, String> oldValues = new HashMap<>();
        Map<Long, String> fieldNames = new HashMap<>();
        for (TicketFieldValue fieldValue : ticketFieldValueRepository.findAllByTicket_TicketId(ticketId)) {
            if (fieldValue.getTemplateField() != null && fieldValue.getTemplateField().getFieldId() != null) {
                oldValues.put(fieldValue.getTemplateField().getFieldId(), fieldValue.getFieldValue());
                fieldNames.put(fieldValue.getTemplateField().getFieldId(), fieldValue.getTemplateField().getFieldName());
            }
        }

        Map<Long, String> newValues = new LinkedHashMap<>();
        for (RitmTemplateDetailVO detail : requestedDetails) {
            if (detail != null && detail.getFieldId() != null) {
                newValues.putIfAbsent(detail.getFieldId(), detail.getValue());
            }
        }

        Set<Long> fieldIds = new TreeSet<>(oldValues.keySet());
        fieldIds.addAll(newValues.keySet());
        templateFieldRepository.findAllById(fieldIds)
                .forEach(field -> fieldNames.put(field.getFieldId(), field.getFieldName()));

        for (Long fieldId : fieldIds) {
            boolean existed = oldValues.containsKey(fieldId);
            boolean requested = newValues.containsKey(fieldId);
            String oldValue = oldValues.get(fieldId);
            String newValue = newValues.get(fieldId);
            if (existed != requested || !Objects.equals(oldValue, newValue)) {
                String fieldName = fieldNames.get(fieldId);
                if (fieldName == null) {
                    throw new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(),
                                    "Template field with ID " + fieldId));
                }
                details.add(buildAuditDetail(audit, fieldName, oldValue, newValue));
            }
        }
    }

    @Transactional
    public TicketCommentVO saveRitmComment(TicketCommentVO commentVO) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            if (commentVO == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM comment data is required"));
            }
            if (commentVO.getTicketId() == null || commentVO.getTicketId() == 0) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM ID is required"));
            }
            if (commentVO.getCommentText() == null || commentVO.getCommentText().isBlank()) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Comment text is required"));
            }
            if (commentVO.getCreatedBy() == null && commentVO.getUpdatedBy() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Comment actor is required"));
            }

            TicketMaster ritm = ticketMasterRepository.findById(commentVO.getTicketId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "RITM with ID " + commentVO.getTicketId())));

            Long actorId = commentVO.getUpdatedBy() != null ? commentVO.getUpdatedBy() : commentVO.getCreatedBy();
            AgentMaster actor = agentMasterRepository.findById(actorId)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Agent with ID " + actorId)));

            Long requestedForId = ritm.getRequestedFor() != null ? ritm.getRequestedFor().getAgentId() : null;
            BPSupportGroup supportGroup = ritm.getSupportGroup();
            boolean actorAllowed = Objects.equals(actorId, requestedForId);
            if (!actorAllowed && supportGroup != null && supportGroup.getSupportGroupId() != null) {
                actorAllowed = supportGroupManagerRepository.findBySupportGroupSupportGroupIdAndAgentAgentId(supportGroup.getSupportGroupId(), actorId).isPresent()
                        || supportGroupMemberRepository.findBySupportGroupSupportGroupIdAndAgentAgentIdAndIsActive(supportGroup.getSupportGroupId(), actorId, true).isPresent();
            }
            if (!actorAllowed) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Only the requested for user or a member/manager of the support group can comment"));
            }

            TicketComment comment;
            if (commentVO.getCommentId() != null) {
                comment = ticketCommentRepository.findById(commentVO.getCommentId())
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "RITM comment with ID " + commentVO.getCommentId())));
                if (!Objects.equals(comment.getTicket().getTicketId(), ritm.getTicketId())) {
                    throw new FlickzzDeskException(INVALID_REQUEST,
                            getDescription(INVALID_REQUEST.getDescription(), "Comment does not belong to the provided RITM"));
                }
                if (!Objects.equals(comment.getCreatedBy(), actorId) && !actorAllowed) {
                    throw new FlickzzDeskException(INVALID_REQUEST,
                            getDescription(INVALID_REQUEST.getDescription(), "You are not allowed to update this comment"));
                }
                String previousText = comment.getCommentText();
                String previousType = comment.getCommentType();
                comment.setCommentText(commentVO.getCommentText());
                comment.setCommentType(commentVO.getCommentType() != null ? GENERAL : previousType);
                comment.setIsInternal(commentVO.getIsInternal() != null ? Boolean.FALSE : comment.getIsInternal());
                comment.setUpdatedBy(actorId);
                comment.setIsActive(true);

                TicketAudit ticketAudit = ticketAuditRepository.saveAndFlush(TicketAudit.builder()
                        .ticket(ritm)
                        .actionType("COMMENT_UPDATE")
                        .description("RITM comment updated")
                        .changedBy(actorId)
                        .build());
                List<TicketAuditDetail> auditDetails = new ArrayList<>();
                if (!Objects.equals(previousText, commentVO.getCommentText())) {
                    auditDetails.add(buildAuditDetail(ticketAudit, "COMMENT", previousText, commentVO.getCommentText()));
                }
                if (commentVO.getCommentType() != null && !Objects.equals(previousType, commentVO.getCommentType())) {
                    auditDetails.add(buildAuditDetail(ticketAudit, "COMMENT_TYPE", previousType, commentVO.getCommentType()));
                }
                if (!auditDetails.isEmpty()) {
                    ticketAuditDetailRepository.saveAllAndFlush(auditDetails);
                }
                comment = ticketCommentRepository.saveAndFlush(comment);
                recordSystemAudit("RitmComment", comment.getCommentId(), UPDATE, previousText,
                        comment.getCommentText(), actorId,
                        ritm.getCompany() != null ? ritm.getCompany().getCompanyId() : null, SUCCESS, null);
                return TicketCommentVO.builder()
                        .commentId(comment.getCommentId())
                        .ticketId(comment.getTicket().getTicketId())
                        .commentType(comment.getCommentType())
                        .commentText(comment.getCommentText())
                        .isInternal(comment.getIsInternal())
                        .createdBy(comment.getCreatedBy())
                        .createdAt(comment.getCreatedAt())
                        .updatedBy(comment.getUpdatedBy())
                        .updatedAt(comment.getUpdatedAt())
                        .isActive(comment.getIsActive())
                        .build();
            }

            comment = TicketComment.builder()
                    .ticket(ritm)
                    .commentType(commentVO.getCommentType() != null ? commentVO.getCommentType() : "GENERAL")
                    .commentText(commentVO.getCommentText())
                    .isInternal(commentVO.getIsInternal() != null ? commentVO.getIsInternal() : false)
                    .createdBy(actorId)
                    .updatedBy(actorId)
                    .isActive(true)
                    .build();
            comment = ticketCommentRepository.saveAndFlush(comment);

            TicketAudit ticketAudit = ticketAuditRepository.saveAndFlush(TicketAudit.builder()
                    .ticket(ritm)
                    .actionType("COMMENT_CREATE")
                    .description("RITM comment added")
                    .changedBy(actorId)
                    .build());
            ticketAuditDetailRepository.saveAllAndFlush(List.of(buildAuditDetail(ticketAudit, "COMMENT", null, comment.getCommentText())));
            recordSystemAudit("RitmComment", comment.getCommentId(), CREATE, null,
                    comment.getCommentText(), actorId,
                    ritm.getCompany() != null ? ritm.getCompany().getCompanyId() : null, SUCCESS, null);

            log.info(generateLog(EXIT, this.getClass().getName()));
            return TicketCommentVO.builder()
                    .commentId(comment.getCommentId())
                    .ticketId(comment.getTicket().getTicketId())
                    .commentType(comment.getCommentType())
                    .commentText(comment.getCommentText())
                    .isInternal(comment.getIsInternal())
                    .createdBy(comment.getCreatedBy())
                    .createdAt(comment.getCreatedAt())
                    .updatedBy(comment.getUpdatedBy())
                    .updatedAt(comment.getUpdatedAt())
                    .isActive(comment.getIsActive())
                    .build();
        } catch (FlickzzDeskException e) {
            recordSystemAudit("RitmComment", commentVO != null ? commentVO.getCommentId() : null,
                    commentVO != null && commentVO.getCommentId() != null ? UPDATE : CREATE, null,
                    commentVO != null ? commentVO.getCommentText() : null,
                    commentVO != null ? (commentVO.getUpdatedBy() != null ? commentVO.getUpdatedBy() : commentVO.getCreatedBy()) : null,
                    null, FAILED, e.getDescription());
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            recordSystemAudit("RitmComment", commentVO != null ? commentVO.getCommentId() : null,
                    commentVO != null && commentVO.getCommentId() != null ? UPDATE : CREATE, null,
                    commentVO != null ? commentVO.getCommentText() : null,
                    commentVO != null ? (commentVO.getUpdatedBy() != null ? commentVO.getUpdatedBy() : commentVO.getCreatedBy()) : null,
                    null, FAILED, e.getMessage());
            log.error("Exception in saveRitmComment method in RitmService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    @Transactional
    public TicketMasterVO assignRitm(RitmRequestVO ritmVO) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            if (ritmVO == null || ritmVO.getRitmId() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM ID is required"));
            }
            if (ritmVO.getAssignedTo() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Assigned to is required"));
            }
            if (ritmVO.getAssignedBy() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Assigned by is required"));
            }

            TicketMaster ritm = ticketMasterRepository.findById(ritmVO.getRitmId())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "RITM with ID " + ritmVO.getRitmId())));

            BPSupportGroup supportGroup = ritm.getSupportGroup();
            if (supportGroup == null || supportGroup.getSupportGroupId() == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM support group is required for assignment"));
            }

            AgentMaster actor = agentMasterRepository.findById(ritmVO.getAssignedBy())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Agent with ID " + ritmVO.getAssignedBy())));
            AgentMaster assignedTo = agentMasterRepository.findById(ritmVO.getAssignedTo())
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Agent with ID " + ritmVO.getAssignedTo())));

            boolean actorIsEligible = supportGroupManagerRepository.findBySupportGroupSupportGroupIdAndAgentAgentId(supportGroup.getSupportGroupId(), actor.getAgentId()).isPresent()
                    || supportGroupMemberRepository.findBySupportGroupSupportGroupIdAndAgentAgentIdAndIsActive(supportGroup.getSupportGroupId(), actor.getAgentId(), true).isPresent();
            if (!actorIsEligible) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Only a member or manager of the support group can assign this RITM"));
            }

            boolean targetIsEligible = supportGroupManagerRepository.findBySupportGroupSupportGroupIdAndAgentAgentId(supportGroup.getSupportGroupId(), assignedTo.getAgentId()).isPresent()
                    || supportGroupMemberRepository.findBySupportGroupSupportGroupIdAndAgentAgentIdAndIsActive(supportGroup.getSupportGroupId(), assignedTo.getAgentId(), true).isPresent();
            if (!targetIsEligible) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Only a member or manager of the support group can be assigned this RITM"));
            }

            List<TicketAuditDetail> auditDetails = new ArrayList<>();
            TicketAudit ticketAudit = ticketAuditRepository.saveAndFlush(TicketAudit.builder()
                    .ticket(ritm)
                    .actionType("ASSIGN")
                    .description("RITM assigned to agent")
                    .changedBy(actor.getAgentId())
                    .build());
            if (!Objects.equals(ritm.getAssignedTo() != null ? ritm.getAssignedTo().getAgentId() : null, assignedTo.getAgentId())) {
                auditDetails.add(buildAuditDetail(ticketAudit, "ASSIGNED_TO",
                        ritm.getAssignedTo() != null ? ritm.getAssignedTo().getAgentName() : null,
                        assignedTo.getAgentName()));
                ritm.setAssignedTo(assignedTo);
                ritm.setUpdatedBy(actor.getAgentId());
            }

            TicketMaster updatedRitm = ticketMasterRepository.saveAndFlush(ritm);
            if (!auditDetails.isEmpty()) {
                ticketAuditDetailRepository.saveAllAndFlush(auditDetails);
            }

            recordSystemAudit("RitmMaster", updatedRitm.getTicketId(), UPDATE, null,
                    updatedRitm.getTicketNumber(), actor.getAgentId(),
                    updatedRitm.getCompany() != null ? updatedRitm.getCompany().getCompanyId() : null,
                    SUCCESS, null);

            notificationService.notifyRitmAssigned(updatedRitm, actor);

            log.info(generateLog(EXIT, this.getClass().getName()));
            return mapper.toRitmMasterVo(updatedRitm);
        } catch (FlickzzDeskException e) {
            recordSystemAudit("RitmMaster", ritmVO != null ? ritmVO.getRitmId() : null, UPDATE, null,
                    null, ritmVO != null ? ritmVO.getAssignedBy() : null,
                    null, FAILED, e.getDescription());
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            recordSystemAudit("RitmMaster", ritmVO != null ? ritmVO.getRitmId() : null, UPDATE, null,
                    null, ritmVO != null ? ritmVO.getAssignedBy() : null,
                    null, FAILED, e.getMessage());
            log.error("Exception in assignRitm method in RitmService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public List<TicketMasterVO> getRitmListByAgentAndRequestType(Long agentId, String requestType) {
        log.info(generateLog("getRitmListByAgentAndRequestType", this.getClass().getName()));
        try {
            if (agentId == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Agent ID is required"));
            }
            if (agentId <= 0) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Agent ID is invalid"));
            }
            if (requestType == null || requestType.isBlank()) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Request type is required"));
            }

            AgentMaster agent = agentMasterRepository.findById(agentId)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "Agent with ID " + agentId)));

            List<TicketMaster> ritmList;
            String normalizedRequestType = requestType.trim();
            if ("requestedByMe".equalsIgnoreCase(normalizedRequestType)) {
                ritmList = ticketMasterRepository.findByRequestedByAgentId(agent.getAgentId());
            } else if ("assignedToMe".equalsIgnoreCase(normalizedRequestType)) {
                ritmList = ticketMasterRepository.findByAssignedToAgentId(agent.getAgentId());
            } else {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Request type must be requestedByMe or assignedToMe"));
            }

            return ritmList.stream().map(mapper::toRitmMasterVo).toList();
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getRitmListByAgentAndRequestType method in RitmService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public List<TicketMasterVO> getAllRitmList(Long orgId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            return ticketMasterRepository.findByCompanyCompanyId(orgId).stream().map(ritm -> mapper.toRitmMasterVo(ritm)).toList();
        } catch (Exception e) {
            log.error("Error occurred while fetching RITM list for organization: {}", orgId, e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    @Transactional
    public PlannedHoursVO updatePlannedHours(PlannedHoursRequestVO request) {
        if (request == null || request.getTicketId() == null || request.getTicketId() <= 0
                || request.getOrgId() == null || request.getOrgId() <= 0
                || request.getAgentId() == null || request.getAgentId() <= 0
                || request.getWorkItemId() == null || request.getWorkItemId() <= 0
                || request.getHoursPlanned() == null || request.getHoursPlanned() < 0
                || request.getMinutesPlanned() == null
                || request.getMinutesPlanned() < 0 || request.getMinutesPlanned() > 59
                || request.getUpdatedBy() == null || request.getUpdatedBy() <= 0) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(),
                            "Valid ticket, organization, agent, work item, planned effort, and updater are required"));
        }

        TicketMaster ticket = ticketMasterRepository.findById(request.getTicketId())
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "Ticket with ID " + request.getTicketId())));
        if (ticket.getCompany() == null
                || !Objects.equals(ticket.getCompany().getCompanyId(), request.getOrgId())) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "Ticket does not belong to the provided organization"));
        }

        AgentMaster agent = agentMasterRepository.findById(request.getAgentId())
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "Agent with ID " + request.getAgentId())));
        if (agent.getOrganization() == null
                || !Objects.equals(agent.getOrganization().getCompanyId(), request.getOrgId())) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "Agent does not belong to the provided organization"));
        }

        WorkItem workItem = workItemRepository.findById(request.getWorkItemId())
                .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "Work item with ID " + request.getWorkItemId())));
        if (workItem.getCompany() == null
                || !Objects.equals(workItem.getCompany().getCompanyId(), request.getOrgId())) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "Work item does not belong to the provided organization"));
        }

        Optional<TicketAgentAllocation> existingAllocation = ticketAgentAllocationRepository
                .findByTicket_TicketIdAndAgent_AgentIdAndWorkItem_ItemId(
                        request.getTicketId(), request.getAgentId(), request.getWorkItemId());
        TicketAgentAllocation allocation;
        if (existingAllocation.isPresent()) {
            allocation = existingAllocation.get();
            allocation.setUpdatedBy(request.getUpdatedBy());
            if (request.getIsUpdatedByAdmin() != null) {
                allocation.setIsUpdaterAdmin(request.getIsUpdatedByAdmin());
            }
        } else {
            allocation = TicketAgentAllocation.builder()
                    .ticket(ticket)
                    .agent(agent)
                    .workItem(workItem)
                    .createdBy(request.getUpdatedBy())
                    .isCreatorAdmin(Boolean.TRUE.equals(request.getIsUpdatedByAdmin()))
                    .build();
        }
        allocation.setPlannedHours(request.getHoursPlanned());
        allocation.setPlannedMinutes(request.getMinutesPlanned());
        return toPlannedHoursVO(ticketAgentAllocationRepository.save(allocation));
    }

    private PlannedHoursVO toPlannedHoursVO(TicketAgentAllocation allocation) {
        return PlannedHoursVO.builder()
                .ticketId(allocation.getTicket().getTicketId())
                .orgId(allocation.getTicket().getCompany().getCompanyId())
                .allocationId(allocation.getAllocationId())
                .agentId(allocation.getAgent().getAgentId())
                .workItemId(allocation.getWorkItem().getItemId())
                .hoursPlanned(allocation.getPlannedHours())
                .minutesPlanned(allocation.getPlannedMinutes())
                .build();
    }

    public List<PlannedHoursVO> getPlannedHours(Long orgId, Long agentId) {
        if (orgId == null || orgId <= 0) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "Organization ID is required and must be valid"));
        }
        if (agentId == null || agentId <= 0) {
            throw new FlickzzDeskException(INVALID_REQUEST,
                    getDescription(INVALID_REQUEST.getDescription(), "Agent ID is required and must be valid"));
        }
        try {
            return ticketAgentAllocationRepository.findByTicket_Company_CompanyIdAndAgent_AgentId(orgId, agentId).stream()
                    .map(this::toPlannedHoursVO)
                    .toList();
        } catch (Exception e) {
            log.error("Error occurred while fetching planned hours for organization: {}", orgId, e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public List<TicketMasterVO> getTicketsByReferenceId(Long ticketReferenceId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            if (ticketReferenceId == null || ticketReferenceId <= 0) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Ticket reference ID is required and must be valid"));
            }

            return ticketMasterRepository.findByTicketReferenceTicketId(ticketReferenceId)
                    .stream()
                    .map(mapper::toRitmMasterVo)
                    .toList();
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getTicketsByReferenceId method in TicketService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public TicketMasterVO getRitmDetailsById(Long ritmId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            if (ritmId == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM ID is required"));
            }
            if (ritmId <= 0) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM ID is invalid"));
            }

            TicketMaster ritm = ticketMasterRepository.findById(ritmId)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "RITM with ID " + ritmId)));

            log.info(generateLog(EXIT, this.getClass().getName()));
            return mapper.toRitmMasterVo(ritm);
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getRitmDetailsById method in RitmService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public List<TicketCommentVO> getRitmCommentsById(Long ritmId) {
        log.info(generateLog("getRitmCommentsById", this.getClass().getName()));
        try {
            if (ritmId == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM ID is required"));
            }
            if (ritmId <= 0) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM ID is invalid"));
            }

            if (!ticketMasterRepository.existsById(ritmId)) {
                throw new FlickzzDeskException(DOES_NOT_EXIST,
                        getDescription(DOES_NOT_EXIST.getDescription(), "RITM with ID " + ritmId));
            }

            List<TicketComment> comments = ticketCommentRepository.findAllByTicket_TicketIdOrderByCommentIdDesc(ritmId);

            return comments.stream().map(comment -> TicketCommentVO.builder()
                    .commentId(comment.getCommentId())
                    .ticketId(comment.getTicket() != null ? comment.getTicket().getTicketId() : null)
                    .commentType(comment.getCommentType())
                    .commentText(comment.getCommentText())
                    .isInternal(comment.getIsInternal())
                    .createdBy(comment.getCreatedBy())
                    .createdAt(comment.getCreatedAt())
                    .updatedBy(comment.getUpdatedBy())
                    .updatedAt(comment.getUpdatedAt())
                    .isActive(comment.getIsActive())
                    .build()).toList();
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getRitmCommentsById method in RitmService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public List<TicketAuditVO> getRitmAuditHistoryById(Long ritmId) {
        log.info(generateLog("getRitmAuditHistoryById", this.getClass().getName()));
        try {
            if (ritmId == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM ID is required"));
            }
            if (ritmId <= 0) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM ID is invalid"));
            }

            TicketMaster ritm = ticketMasterRepository.findById(ritmId)
                    .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                            getDescription(DOES_NOT_EXIST.getDescription(), "RITM with ID " + ritmId)));

            List<TicketAudit> audits = ticketAuditRepository.findAllByTicket_TicketIdOrderByAuditIdDesc(ritmId);

            return audits.stream().map(audit -> TicketAuditVO.builder()
                    .auditId(audit.getAuditId())
                    .actionType(audit.getActionType())
                    .description(audit.getDescription())
                    .auditDetails(audit.getAuditDetails() != null ? audit.getAuditDetails().stream().map(detail -> TicketAuditDetailVO.builder()
                            .auditDetailId(detail.getAuditDetailId())
                            .fieldName(detail.getFieldName())
                            .oldValue(detail.getOldValue())
                            .newValue(detail.getNewValue())
                            .build()).toList() : null)
                    .changedBy(audit.getChangedBy())
                    .changedAt(audit.getChangedAt())
                    .build()).toList();
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getRitmAuditHistoryById method in RitmService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public List<TicketAuditHistoryVO> getTicketAuditHistoryByCompanyId(Long companyId) {
        log.info(generateLog("getTicketAuditHistoryByCompanyId", this.getClass().getName()));
        try {
            if (companyId == null || companyId <= 0) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "Company ID is required and must be valid"));
            }

            return ticketAuditDetailRepository.findAllByCompanyId(companyId).stream()
                    .map(detail -> TicketAuditHistoryVO.builder()
                            .auditDetailId(detail.getAuditDetailId())
                            .auditId(detail.getAudit().getAuditId())
                            .ritmNumber(detail.getAudit().getTicket().getTicketNumber())
                            .fieldName(detail.getFieldName())
                            .oldValue(detail.getOldValue())
                            .newValue(detail.getNewValue())
                            .changedBy(detail.getAudit().getChangedBy())
                            .changedAt(detail.getAudit().getChangedAt())
                            .build())
                    .toList();
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getTicketAuditHistoryByCompanyId method in TicketService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public List<TicketMasterVO> getRitmsByAssignment(RitmAssignmentRequestVO request) {
        log.info(generateLog("getRitmsByAssignment", this.getClass().getName()));
        try {
            if (request == null) {
                throw new FlickzzDeskException(INVALID_REQUEST,
                        getDescription(INVALID_REQUEST.getDescription(), "RITM assignment request data is required"));
            }

            List<Long> supportGroupIds = request.getSupportGroupIds() == null ? Collections.emptyList() : request.getSupportGroupIds().stream()
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            supportGroupIds.forEach(supportGroupId -> {
                if (supportGroupId <= 0) {
                    throw new FlickzzDeskException(INVALID_REQUEST,
                            getDescription(INVALID_REQUEST.getDescription(), "Support group ID is invalid"));
                }
            });

            Long agentId = request.getAgentId();
            if (agentId != null) {
                if (agentId <= 0) {
                    throw new FlickzzDeskException(INVALID_REQUEST,
                            getDescription(INVALID_REQUEST.getDescription(), "Agent ID is invalid"));
                }
                agentMasterRepository.findById(agentId)
                        .orElseThrow(() -> new FlickzzDeskException(DOES_NOT_EXIST,
                                getDescription(DOES_NOT_EXIST.getDescription(), "Agent with ID " + agentId)));
            }

            List<TicketMaster> ritms;
            if (agentId != null) {
                ritms = ticketMasterRepository.findByAssignedToAgentId(agentId);
            } else {
                ritms = ticketMasterRepository.findByAssignedToIsNullAndSupportGroupSupportGroupIdIn(supportGroupIds);
            }

            return ritms.stream().map(mapper::toRitmMasterVo).toList();
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            log.error("Exception in getRitmsByAssignment method in RitmService", e);
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public List<TicketMasterVO> getUnassignedRitms(Long supportGroupId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            List<TicketMaster> ritms = ticketMasterRepository.findByAssignedToIsNullAndSupportGroupSupportGroupId(supportGroupId);
            return ritms.stream().map(mapper::toRitmMasterVo).toList();
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    public List<TicketMasterVO> getRitmListByStatus(Long statusId, Long supportGroupId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        try {
            List<TicketMaster> ritms = new ArrayList<>();
            if (statusId == -1) {
                ritms = ticketMasterRepository.findBySupportGroupSupportGroupIdAndStatusIsActiveFalse(supportGroupId);
            } else {
                ritms = ticketMasterRepository.findByStatusStatusIdAndSupportGroupSupportGroupId(statusId, supportGroupId);
            }
            return ritms.stream().map(mapper::toRitmMasterVo).toList();
        } catch (FlickzzDeskException e) {
            throw new FlickzzDeskException(e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            throw new FlickzzDeskException(DEFAULT_ERROR_CODE);
        }
    }

    @Transactional
    public List<WorkItemRequestTypeMappingVO> createRequestTypeWorkItemMapping(WorkItemRequestTypeMappingRequestVO request) {
        validateRequest(request, false);
        TicketService.AssignmentContext context = loadContext(request);
        List<RequestTypeMaster> requestTypes = loadRequestTypes(request, context.company().getCompanyId());
        List<WorkItemRequestTypeMapping> existing = workItemRequestTypeMappingRepository
                .findByCompany_CompanyIdAndWorkItem_ItemIdOrderByMappingIdAsc(
                        context.company().getCompanyId(), context.workItem().getItemId());
        Map<Long, WorkItemRequestTypeMapping> byRequestType = existing.stream()
                .collect(Collectors.toMap(mapping -> mapping.getRequestType().getRequestTypeId(),
                        Function.identity(), (first, ignored) -> first));

        List<WorkItemRequestTypeMapping> alreadyActive = requestTypes.stream()
                .map(type -> byRequestType.get(type.getRequestTypeId()))
                .filter(Objects::nonNull)
                .filter(mapping -> Boolean.TRUE.equals(mapping.getIsActive()))
                .toList();
        if (!alreadyActive.isEmpty()) {
            throw new FlickzzDeskException(ALREADY_EXISTS,
                    getDescription(ALREADY_EXISTS.getDescription(), "work item request type assignment"));
        }

        LocalDateTime now = LocalDateTime.now();
        List<WorkItemRequestTypeMapping> mappings = requestTypes.stream()
                .map(type -> {
                    WorkItemRequestTypeMapping mapping = byRequestType.get(type.getRequestTypeId());
                    if (mapping == null) {
                        mapping = WorkItemRequestTypeMapping.builder()
                                .company(context.company())
                                .workItem(context.workItem())
                                .requestType(type)
                                .createdBy(request.getCreatedBy())
                                .isCreatorAdmin(request.getIsCreatedByAdmin())
                                .createdAt(now)
                                .build();
                    }
                    mapping.setIsActive(true);
                    mapping.setUpdatedBy(request.getUpdatedBy());
                    mapping.setIsUpdaterAdmin(request.getIsUpdatedByAdmin());
                    mapping.setUpdatedAt(request.getUpdatedBy() == null ? null : now);
                    return mapping;
                })
                .toList();

        return workItemRequestTypeMappingRepository.saveAllAndFlush(mappings).stream().map(this::toVO).toList();
    }

    private void validateRequest(WorkItemRequestTypeMappingRequestVO request, boolean updating) {
        if (request == null || request.getCompanyId() == null || request.getCompanyId() <= 0
                || request.getWorkItemId() == null || request.getWorkItemId() <= 0
                || request.getRequestTypeIds() == null
                || (!updating && request.getRequestTypeIds().isEmpty())
                || request.getRequestTypeIds().stream().anyMatch(id -> id == null || id <= 0)
                || new HashSet<>(request.getRequestTypeIds()).size() != request.getRequestTypeIds().size()
                || request.getCreatedBy() == null || request.getCreatedBy() <= 0
                || request.getIsCreatedByAdmin() == null
                || (updating && (request.getUpdatedBy() == null || request.getUpdatedBy() <= 0
                || request.getIsUpdatedByAdmin() == null))) {
            throw invalidRequest("Invalid work item request type assignment data");
        }
    }

    private TicketService.AssignmentContext loadContext(WorkItemRequestTypeMappingRequestVO request) {
        return loadContext(request.getCompanyId(), request.getWorkItemId());
    }

    private List<RequestTypeMaster> loadRequestTypes(WorkItemRequestTypeMappingRequestVO request, Long companyId) {
        List<RequestTypeMaster> requestTypes = requestTypeRepository.findAllById(request.getRequestTypeIds());
        Map<Long, RequestTypeMaster> byId = requestTypes.stream()
                .collect(Collectors.toMap(RequestTypeMaster::getRequestTypeId, Function.identity()));
        for (Long requestTypeId : request.getRequestTypeIds()) {
            RequestTypeMaster requestType = byId.get(requestTypeId);
            if (requestType == null || !Boolean.TRUE.equals(requestType.getIsActive())
                    || requestType.getCompany() == null
                    || !companyId.equals(requestType.getCompany().getCompanyId())) {
                throw invalidField("Request type ID " + requestTypeId + " is not active for the provided company");
            }
        }
        return request.getRequestTypeIds().stream().map(byId::get).toList();
    }

    private WorkItemRequestTypeMappingVO toVO(WorkItemRequestTypeMapping mapping) {
        return WorkItemRequestTypeMappingVO.builder()
                .mappingId(mapping.getMappingId())
                .companyId(mapping.getCompany().getCompanyId())
                .workItemId(mapping.getWorkItem().getItemId())
                .workItemCode(mapping.getWorkItem().getCode())
                .workItemLabel(mapping.getWorkItem().getDescription())
                .requestTypeId(mapping.getRequestType().getRequestTypeId())
                .requestTypeName(mapping.getRequestType().getRequestTypeName())
                .isActive(mapping.getIsActive())
                .createdBy(mapping.getCreatedBy())
                .isCreatedByAdmin(mapping.getIsCreatorAdmin())
                .createdAt(mapping.getCreatedAt())
                .updatedBy(mapping.getUpdatedBy())
                .isUpdatedByAdmin(mapping.getIsUpdaterAdmin())
                .updatedAt(mapping.getUpdatedAt())
                .build();
    }

    private TicketService.AssignmentContext loadContext(Long companyId, Long workItemId) {
        CompanyMaster company = companyMasterRepository.findById(companyId)
                .filter(value -> Boolean.TRUE.equals(value.getIsActive()))
                .orElseThrow(() -> notFound("Active company with ID " + companyId));
        WorkItem workItem = workItemRepository.findById(workItemId)
                .filter(value -> Boolean.TRUE.equals(value.getIsActive()))
                .orElseThrow(() -> notFound("Active work item with ID " + workItemId));
        ensureWorkItemCompany(workItem, company);
        return new TicketService.AssignmentContext(company, workItem);
    }

    private FlickzzDeskException invalidField(String message) {
        return new FlickzzDeskException(INVALID_FIELD,
                getDescription(INVALID_FIELD.getDescription(), message));
    }

    private void ensureWorkItemCompany(WorkItem workItem, CompanyMaster company) {
        if (workItem.getCompany() == null
                || !company.getCompanyId().equals(workItem.getCompany().getCompanyId())) {
            throw invalidField("Work item does not belong to the provided company");
        }
    }

    @Transactional
    public List<WorkItemRequestTypeMappingVO> updateRequestTypeWorkItemMapping(WorkItemRequestTypeMappingRequestVO request) {
        validateRequest(request, true);
        TicketService.AssignmentContext context = loadContext(request);
        List<RequestTypeMaster> requestTypes = loadRequestTypes(request, context.company().getCompanyId());
        List<WorkItemRequestTypeMapping> existing = workItemRequestTypeMappingRepository
                .findByCompany_CompanyIdAndWorkItem_ItemIdOrderByMappingIdAsc(
                        context.company().getCompanyId(), context.workItem().getItemId());
        Map<Long, WorkItemRequestTypeMapping> byRequestType = existing.stream()
                .collect(Collectors.toMap(mapping -> mapping.getRequestType().getRequestTypeId(),
                        Function.identity(), (first, ignored) -> first));
        Set<Long> selectedIds = request.getRequestTypeIds().stream().collect(Collectors.toSet());
        LocalDateTime now = LocalDateTime.now();

        for (WorkItemRequestTypeMapping mapping : existing) {
            if (Boolean.TRUE.equals(mapping.getIsActive())
                    && !selectedIds.contains(mapping.getRequestType().getRequestTypeId())) {
                mapping.setIsActive(false);
                setUpdater(mapping, request.getUpdatedBy(), request.getIsUpdatedByAdmin(), now);
            }
        }

        List<WorkItemRequestTypeMapping> mappings = requestTypes.stream()
                .map(type -> {
                    WorkItemRequestTypeMapping mapping = byRequestType.get(type.getRequestTypeId());
                    if (mapping == null) {
                        mapping = WorkItemRequestTypeMapping.builder()
                                .company(context.company())
                                .workItem(context.workItem())
                                .requestType(type)
                                .createdBy(request.getCreatedBy())
                                .isCreatorAdmin(request.getIsCreatedByAdmin())
                                .createdAt(now)
                                .build();
                    }
                    mapping.setIsActive(true);
                    setUpdater(mapping, request.getUpdatedBy(), request.getIsUpdatedByAdmin(), now);
                    return mapping;
                })
                .toList();

        workItemRequestTypeMappingRepository.saveAll(existing);
        return workItemRequestTypeMappingRepository.saveAllAndFlush(mappings).stream().map(this::toVO).toList();
    }

    private void setUpdater(WorkItemRequestTypeMapping mapping, Long updatedBy,
                            Boolean isUpdatedByAdmin, LocalDateTime updatedAt) {
        mapping.setUpdatedBy(updatedBy);
        mapping.setIsUpdaterAdmin(isUpdatedByAdmin);
        mapping.setUpdatedAt(updatedAt);
    }

    @Transactional(readOnly = true)
    public List<WorkItemRequestTypeMappingVO> listRequestTypeWorkItemMappings(Long companyId, Long workItemId) {
        if (companyId == null || companyId <= 0 || (workItemId != null && workItemId <= 0)) {
            throw invalidRequest("Company ID and a valid optional work item ID are required");
        }
        CompanyMaster company = companyMasterRepository.findById(companyId)
                .filter(value -> Boolean.TRUE.equals(value.getIsActive()))
                .orElseThrow(() -> notFound("Active company with ID " + companyId));
        if (workItemId != null) {
            WorkItem workItem = workItemRepository.findById(workItemId)
                    .filter(value -> Boolean.TRUE.equals(value.getIsActive()))
                    .orElseThrow(() -> notFound("Active work item with ID " + workItemId));
            ensureWorkItemCompany(workItem, company);
        }

        List<WorkItemRequestTypeMapping> mappings = workItemId == null
                ? workItemRequestTypeMappingRepository.findByCompany_CompanyIdAndIsActiveTrueOrderByMappingIdAsc(companyId)
                : workItemRequestTypeMappingRepository.findByCompany_CompanyIdAndWorkItem_ItemIdAndIsActiveTrueOrderByMappingIdAsc(
                companyId, workItemId);
        return mappings.stream().map(this::toVO).toList();
    }

    @Transactional
    public void deleteRequestTypeWorkItemMapping(WorkItemRequestTypeMappingRequestVO request) {
        if (request.getCompanyId() == null || request.getCompanyId() <= 0 || request.getMappingid() == null || request.getMappingid() <= 0
                || request.getDeletedBy() == null || request.getDeletedBy() <= 0 || request.getIsDeletedByAdmin() == null) {
            throw invalidRequest("Company, work item, and delete audit data are required");
        }
        Optional<WorkItemRequestTypeMapping> mappings = workItemRequestTypeMappingRepository
                .findByCompany_CompanyIdAndMappingIdAndIsActiveTrue(request.getCompanyId(), request.getMappingid());
        if (mappings.isEmpty()) {
            throw notFound("Active work item request type assignment for work item ID " + request.getMappingid());
        }
        workItemRequestTypeMappingRepository.delete(mappings.get());
    }

    @Transactional
    public List<WorkItemEffortTypeMappingVO> createEffortTypeWorkItemMappings(
            WorkItemEffortTypeMappingRequestVO request) {
        validateEffortTypeMappingsRequest(request);
        AssignmentContext context = loadContext(request.getCompanyId(), request.getWorkItemId());
        List<EffortType> effortTypes = loadEffortTypes(request, request.getCompanyId());
        List<WorkItemEffortTypeMapping> existing = workItemEffortTypeMappingRepository
                .findByCompany_CompanyIdAndWorkItem_ItemIdOrderByMappingIdAsc(
                        request.getCompanyId(), request.getWorkItemId());
        Map<Long, WorkItemEffortTypeMapping> byEffortType = existing.stream()
                .collect(Collectors.toMap(mapping -> mapping.getEffortType().getEffortTypeId(),
                        Function.identity(), (first, ignored) -> first));
        if (effortTypes.stream()
                .map(type -> byEffortType.get(type.getEffortTypeId()))
                .filter(Objects::nonNull)
                .anyMatch(mapping -> Boolean.TRUE.equals(mapping.getIsActive()))) {
            throw new FlickzzDeskException(ALREADY_EXISTS,
                    getDescription(ALREADY_EXISTS.getDescription(), "work item effort type assignment"));
        }

        LocalDateTime now = LocalDateTime.now();
        List<WorkItemEffortTypeMapping> mappings = effortTypes.stream()
                .map(type -> {
                    WorkItemEffortTypeMapping mapping = byEffortType.get(type.getEffortTypeId());
                    if (mapping == null) {
                        mapping = WorkItemEffortTypeMapping.builder()
                                .company(context.company())
                                .workItem(context.workItem())
                                .effortType(type)
                                .createdBy(request.getCreatedBy())
                                .isCreatorAdmin(request.getIsCreatedByAdmin())
                                .createdAt(now)
                                .build();
                    }
                    mapping.setIsActive(true);
                    mapping.setUpdatedBy(request.getUpdatedBy());
                    mapping.setIsUpdaterAdmin(request.getIsUpdatedByAdmin());
                    mapping.setUpdatedAt(request.getUpdatedBy() == null ? null : now);
                    return mapping;
                })
                .toList();
        return workItemEffortTypeMappingRepository.saveAllAndFlush(mappings)
                .stream().map(this::toEffortTypeMappingVO).toList();
    }

    private void validateEffortTypeMappingsRequest(WorkItemEffortTypeMappingRequestVO request) {
        if (request == null || request.getCompanyId() == null || request.getCompanyId() <= 0
                || request.getWorkItemId() == null || request.getWorkItemId() <= 0
                || request.getEffortTypeIds() == null || request.getEffortTypeIds().isEmpty()
                || request.getEffortTypeIds().stream().anyMatch(id -> id == null || id <= 0)
                || new HashSet<>(request.getEffortTypeIds()).size() != request.getEffortTypeIds().size()
                || request.getCreatedBy() == null || request.getCreatedBy() <= 0
                || request.getIsCreatedByAdmin() == null) {
            throw invalidRequest("Invalid work item effort type assignment data");
        }
    }

    private List<EffortType> loadEffortTypes(WorkItemEffortTypeMappingRequestVO request, Long companyId) {
        List<EffortType> effortTypes = effortTypeRepository.findAllById(request.getEffortTypeIds());
        Map<Long, EffortType> byId = effortTypes.stream()
                .collect(Collectors.toMap(EffortType::getEffortTypeId, Function.identity()));
        for (Long effortTypeId : request.getEffortTypeIds()) {
            EffortType effortType = byId.get(effortTypeId);
            if (effortType == null || !Boolean.TRUE.equals(effortType.getIsActive())
                    || effortType.getCompany() == null
                    || !companyId.equals(effortType.getCompany().getCompanyId())) {
                throw invalidField("Effort type ID " + effortTypeId + " is not active for the provided company");
            }
        }
        return request.getEffortTypeIds().stream().map(byId::get).toList();
    }

    private WorkItemEffortTypeMappingVO toEffortTypeMappingVO(WorkItemEffortTypeMapping mapping) {
        return WorkItemEffortTypeMappingVO.builder()
                .mappingId(mapping.getMappingId())
                .companyId(mapping.getCompany().getCompanyId())
                .workItemId(mapping.getWorkItem().getItemId())
                .workItemCode(mapping.getWorkItem().getCode())
                .workItemLabel(mapping.getWorkItem().getDescription())
                .effortTypeId(mapping.getEffortType().getEffortTypeId())
                .isActive(mapping.getIsActive())
                .createdBy(mapping.getCreatedBy())
                .isCreatedByAdmin(mapping.getIsCreatorAdmin())
                .createdAt(mapping.getCreatedAt())
                .updatedBy(mapping.getUpdatedBy())
                .isUpdatedByAdmin(mapping.getIsUpdaterAdmin())
                .updatedAt(mapping.getUpdatedAt())
                .build();
    }

    @Transactional
    public WorkItemEffortTypeMappingVO updateEffortTypeWorkItemMapping(
            WorkItemEffortTypeMappingRequestVO request) {
        validateEffortTypeMappingRequest(request, true);
        AssignmentContext context = loadContext(request.getCompanyId(), request.getWorkItemId());
        EffortType effortType = loadEffortType(request.getEffortTypeId(), request.getCompanyId());
        WorkItemEffortTypeMapping mapping = workItemEffortTypeMappingRepository
                .findByCompany_CompanyIdAndMappingIdAndIsActiveTrue(
                        request.getCompanyId(), request.getMappingId())
                .orElseThrow(() -> notFound(
                        "Active work item effort type assignment with ID " + request.getMappingId()));

        boolean duplicate = workItemEffortTypeMappingRepository
                .findByCompany_CompanyIdAndWorkItem_ItemIdOrderByMappingIdAsc(
                        request.getCompanyId(), request.getWorkItemId())
                .stream()
                .anyMatch(existing -> !existing.getMappingId().equals(mapping.getMappingId())
                        && Boolean.TRUE.equals(existing.getIsActive())
                        && request.getEffortTypeId().equals(existing.getEffortType().getEffortTypeId()));
        if (duplicate) {
            throw new FlickzzDeskException(ALREADY_EXISTS,
                    getDescription(ALREADY_EXISTS.getDescription(), "work item effort type assignment"));
        }

        mapping.setWorkItem(context.workItem());
        mapping.setEffortType(effortType);
        mapping.setUpdatedBy(request.getUpdatedBy());
        mapping.setIsUpdaterAdmin(request.getIsUpdatedByAdmin());
        mapping.setUpdatedAt(LocalDateTime.now());
        return toEffortTypeMappingVO(workItemEffortTypeMappingRepository.saveAndFlush(mapping));
    }

    private void validateEffortTypeMappingRequest(WorkItemEffortTypeMappingRequestVO request, boolean updating) {
        if (request == null || request.getCompanyId() == null || request.getCompanyId() <= 0
                || request.getWorkItemId() == null || request.getWorkItemId() <= 0
                || request.getEffortTypeId() == null || request.getEffortTypeId() <= 0) {
            throw invalidRequest("Invalid work item effort type assignment data");
        }
        if (updating && (request.getUpdatedBy() == null || request.getUpdatedBy() <= 0
                || request.getIsUpdatedByAdmin() == null)) {
            throw invalidRequest("Invalid work item effort type assignment data");
        }
        if (!updating && (request.getCreatedBy() == null || request.getCreatedBy() <= 0
                || request.getIsCreatedByAdmin() == null)) {
            throw invalidRequest("Invalid work item effort type assignment data");
        }
    }

    private EffortType loadEffortType(Long effortTypeId, Long companyId) {
        EffortType effortType = effortTypeRepository.findByEffortTypeIdAndCompany_CompanyId(effortTypeId, companyId)
                .filter(value -> Boolean.TRUE.equals(value.getIsActive()))
                .orElseThrow(() -> invalidField(
                        "Effort type ID " + effortTypeId + " is not active for the provided company"));
        return effortType;
    }

    @Transactional(readOnly = true)
    public List<WorkItemEffortTypeMappingVO> listEffortTypeWorkItemMappings(Long companyId, Long workItemId) {
        if (companyId == null || companyId <= 0 || (workItemId != null && workItemId <= 0)) {
            throw invalidRequest("Company ID and a valid optional work item ID are required");
        }
        CompanyMaster company = companyMasterRepository.findById(companyId)
                .filter(value -> Boolean.TRUE.equals(value.getIsActive()))
                .orElseThrow(() -> notFound("Active company with ID " + companyId));
        if (workItemId != null) {
            WorkItem workItem = workItemRepository.findById(workItemId)
                    .filter(value -> Boolean.TRUE.equals(value.getIsActive()))
                    .orElseThrow(() -> notFound("Active work item with ID " + workItemId));
            ensureWorkItemCompany(workItem, company);
        }

        List<WorkItemEffortTypeMapping> mappings = workItemId == null
                ? workItemEffortTypeMappingRepository
                .findByCompany_CompanyIdAndIsActiveTrueOrderByMappingIdAsc(companyId)
                : workItemEffortTypeMappingRepository
                .findByCompany_CompanyIdAndWorkItem_ItemIdAndIsActiveTrueOrderByMappingIdAsc(
                        companyId, workItemId);
        return mappings.stream().map(this::toEffortTypeMappingVO).toList();
    }

    @Transactional(readOnly = true)
    public List<EffortTypeVO> listActiveEffortTypeWorkItemMappings(Long workItemId) {
        if (workItemId == null || workItemId <= 0) {
            throw invalidRequest("Work item ID is required");
        }

        WorkItem workItem = workItemRepository.findById(workItemId)
                .filter(value -> Boolean.TRUE.equals(value.getIsActive()))
                .orElseThrow(() -> notFound("Active work item with ID " + workItemId));
        List<EffortType> effortTypes = workItemEffortTypeMappingRepository
                .findByCompany_CompanyIdAndWorkItem_ItemIdAndIsActiveTrueAndEffortType_IsActiveTrueOrderByEffortType_SequenceAscEffortType_EffortTypeIdAsc(
                        workItem.getCompany().getCompanyId(), workItem.getItemId())
                .stream()
                .map(WorkItemEffortTypeMapping::getEffortType)
                .toList();
        return mapper.toEffortTypeVOList(effortTypes);
    }

    @Transactional
    public void deleteEffortTypeWorkItemMapping(WorkItemEffortTypeMappingRequestVO request) {
        if (request == null || request.getCompanyId() == null || request.getCompanyId() <= 0
                || request.getMappingId() == null || request.getMappingId() <= 0
                || request.getDeletedBy() == null || request.getDeletedBy() <= 0
                || request.getIsDeletedByAdmin() == null) {
            throw invalidRequest("Company, mapping ID, and delete audit data are required");
        }
        WorkItemEffortTypeMapping mapping = workItemEffortTypeMappingRepository
                .findByCompany_CompanyIdAndMappingIdAndIsActiveTrue(
                        request.getCompanyId(), request.getMappingId())
                .orElseThrow(() -> notFound(
                        "Active work item effort type assignment with ID " + request.getMappingId()));
        workItemEffortTypeMappingRepository.delete(mapping);
    }

    private record TicketCreationContext(WorkItem workItem, RequestTypeMaster requestType) {
    }

    private record AssignmentContext(CompanyMaster company, WorkItem workItem) {
    }
}
