package com.flickzz.desk.controller;

import com.flickzz.desk.config.FlickzzDeskResponse;
import com.flickzz.desk.service.RequirementService;
import com.flickzz.desk.vo.*;
import com.flickzz.desk.vo.request.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.flickzz.desk.config.FlickzzDeskConstants.*;
import static com.flickzz.desk.config.FlickzzDeskResponseHandler.handleSuccessResponse;
import static com.flickzz.desk.config.FlickzzDeskSuccessCodes.*;
import static com.flickzz.desk.config.FlickzzDeskUtility.generateLog;
import static com.flickzz.desk.config.FlickzzDeskUtility.getDescription;

@CrossOrigin
@RestController
@RequestMapping("/requirement")
public class RequirementController {

    private static final Logger log = LoggerFactory.getLogger(RequirementController.class);

    private final RequirementService requirementService;

    public RequirementController(RequirementService requirementService) {
        this.requirementService = requirementService;
    }

    @PostMapping("/create")
    public ResponseEntity<FlickzzDeskResponse> createRequirement(@RequestBody RequirementRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        RequirementMasterVO response = requirementService.createRequirement(request);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(CREATE_SUCCESS,
                getDescription(CREATE_SUCCESS.getDescription(), "Requirement"), response);
    }

    @PostMapping("/update")
    public ResponseEntity<FlickzzDeskResponse> updateRequirement(@RequestBody RequirementRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        RequirementMasterVO response = requirementService.updateRequirement(request);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(UPDATE_SUCCESS,
                getDescription(UPDATE_SUCCESS.getDescription(), "Requirement"), response);
    }

    @DeleteMapping("/delete/{companyId}/{requirementId}")
    public ResponseEntity<FlickzzDeskResponse> deleteRequirement(
            @PathVariable Long companyId,
            @PathVariable Long requirementId,
            @RequestParam(required = false) Long deletedBy) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        requirementService.deleteRequirement(companyId, requirementId, deletedBy);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(DELETE_SUCCESS,
                getDescription(DELETE_SUCCESS.getDescription(), "Requirement"));
    }

    @GetMapping("/list/{companyId}")
    public ResponseEntity<FlickzzDeskResponse> getRequirements(@PathVariable Long companyId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<RequirementMasterVO> response = requirementService.getRequirements(companyId, INACTIVE);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Requirements"), response);
    }

    @GetMapping("/list/active/{companyId}")
    public ResponseEntity<FlickzzDeskResponse> getActiveRequirements(@PathVariable Long companyId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<RequirementMasterVO> response = requirementService.getRequirements(companyId, ACTIVE);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Active Requirements"), response);
    }

    @GetMapping("/list/bp/requirements/{orgId}")
    public ResponseEntity<FlickzzDeskResponse> getRequirementsFromActiveBusinessPartners(@PathVariable Long orgId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<RequirementMasterVO> response = requirementService.getBpRequirements(orgId);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Business Partner Requirements"), response);
    }

    @PostMapping("/status/change")
    public ResponseEntity<FlickzzDeskResponse> changeRequirementStatus(
            @RequestBody RequirementStatusRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        RequirementMasterVO response = requirementService.changeRequirementStatus(request);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(UPDATE_SUCCESS,
                getDescription(UPDATE_SUCCESS.getDescription(), "Requirement status"), response);
    }

    @GetMapping("/get/code/{orgId}")
    public ResponseEntity<FlickzzDeskResponse> getRequirementCode(@PathVariable Long orgId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        String response = requirementService.getNextRequirementCode(orgId);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Requirement Code"), response);
    }

    @PostMapping("/get/bp")
    public ResponseEntity<FlickzzDeskResponse> getBusinessPartnerCompany(
            @RequestBody RequirementBusinessPartnerRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<BusinessPartnerCompanyVO> response = requirementService.getBusinessPartnerCompany(request);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Business Partner Company"), response);
    }

    @PostMapping("/validate/resources")
    public ResponseEntity<FlickzzDeskResponse> validateAgentsForOpenings(
            @RequestBody AgentOpeningsValidationRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<OpeningAgentsValidationVO> response = requirementService.validateAgentsForOpenings(request);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Opening agent validation"), response);
    }

    @PostMapping("/propose")
    public ResponseEntity<FlickzzDeskResponse> proposeAgentsForOpenings(
            @RequestBody AgentOpeningsValidationRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<OpeningAgentsValidationVO> response = requirementService.proposeAgentsForOpenings(request);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(CREATE_SUCCESS,
                getDescription(CREATE_SUCCESS.getDescription(), "Resource proposals"), response);
    }

    @PostMapping("/get/partner/openings")
    public ResponseEntity<FlickzzDeskResponse> getRequirementOpenings(
            @RequestBody RequirementProposalRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        Page<RequirementOpeningVO> response = requirementService.getRequirementOpenings(
                request.getPartnerOrgId(), request.getRequirementId(), request.getSearch(),
                request.getPage() == null ? 0 : request.getPage(),
                request.getSize() == null ? 10 : request.getSize());
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Resource proposals"), response);
    }

    @GetMapping("/get/partner/proposed-requirements/{partnerOrgId}")
    public ResponseEntity<FlickzzDeskResponse> getProposedRequirements(
            @PathVariable Long partnerOrgId,
            @RequestParam(required = false) String requirementCode,
            @RequestParam(required = false) String partnerCompany,
            @RequestParam(required = false) String proposedBy,
            @RequestParam(required = false) String requirementName,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        Page<ProposedRequirementVO> response = requirementService.getProposedRequirements(
                partnerOrgId, requirementCode, partnerCompany, proposedBy, requirementName, search, page, size);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Proposed requirements"), response);
    }

    @PostMapping("/get/partner/proposals")
    public ResponseEntity<FlickzzDeskResponse> getOpeningProposals(
            @RequestBody OpeningProposalsRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        Page<RequirementResourceProposalVO> response = requirementService.getOpeningProposals(request);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Opening resource proposals"), response);
    }
}
