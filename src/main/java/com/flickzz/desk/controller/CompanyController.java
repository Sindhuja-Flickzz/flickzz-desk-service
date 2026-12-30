package com.flickzz.desk.controller;

import com.flickzz.desk.config.FlickzzDeskResponse;
import com.flickzz.desk.service.CompanyService;
import com.flickzz.desk.vo.BusinessPartnerVO;
import com.flickzz.desk.vo.CompanyMasterVO;
import com.flickzz.desk.vo.request.CompanyMasterRequestVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
@RequestMapping("/company")
public class CompanyController {

    private static final Logger log = LoggerFactory.getLogger(CompanyController.class);

    @Autowired
    private CompanyService companyService;

    @GetMapping("/{companyId}")
    public ResponseEntity<FlickzzDeskResponse> getCompanyInfo(@PathVariable String companyId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        CompanyMasterVO response = companyService.getCompanyInfo(companyId);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS, getDescription(FETCH_SUCCESS.getDescription(), COMPANY), response);
    }

    @PostMapping("/update")
    public ResponseEntity<FlickzzDeskResponse> updateCompany(@RequestBody CompanyMasterRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        CompanyMasterVO response = companyService.updateCompany(request);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(UPDATE_SUCCESS, getDescription(UPDATE_SUCCESS.getDescription(), COMPANY),
                response);
    }

    @DeleteMapping("/delete/{companyId}")
    public ResponseEntity<FlickzzDeskResponse> deleteCompany(@PathVariable String companyId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        companyService.deleteCompany(companyId);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(DELETE_SUCCESS, getDescription(DELETE_SUCCESS.getDescription(), COMPANY));
    }

    @GetMapping("/list")
    public ResponseEntity<FlickzzDeskResponse> listCompanies() {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        List<CompanyMasterVO> response = companyService.listCompanies();

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS, getDescription(FETCH_SUCCESS.getDescription(), COMPANY), response);
    }

    @GetMapping("/provider/list/{orgId}")
    public ResponseEntity<FlickzzDeskResponse> listServiceProviderList(@PathVariable String orgId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        List<BusinessPartnerVO> response = companyService.listServiceProviderList(Long.valueOf(orgId), INACTIVE);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS, getDescription(FETCH_SUCCESS.getDescription(), COMPANY_ROLE),
                response);

    }

    @GetMapping("/active/provider/list/{orgId}")
    public ResponseEntity<FlickzzDeskResponse> listServiceActiveProviderList(@PathVariable String orgId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        List<BusinessPartnerVO> response = companyService.listServiceProviderList(Long.valueOf(orgId), ACTIVE);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS, getDescription(FETCH_SUCCESS.getDescription(), COMPANY_ROLE),
                response);

    }

    @GetMapping("/uid/{uid}")
    public ResponseEntity<FlickzzDeskResponse> getCompanyInfoByUid(@PathVariable String uid) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        CompanyMasterVO response = companyService.getCompanyInfoByUid(uid);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS, getDescription(FETCH_SUCCESS.getDescription(), COMPANY), response);
    }
}
