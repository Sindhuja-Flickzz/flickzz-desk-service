package com.flickzz.desk.controller;

import com.flickzz.desk.config.FlickzzDeskResponse;
import com.flickzz.desk.service.ServiceMasterService;
import com.flickzz.desk.vo.ServiceMasterVO;
import com.flickzz.desk.vo.request.ServiceMasterCreateRequestVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.flickzz.desk.config.FlickzzDeskConstants.ENTRY;
import static com.flickzz.desk.config.FlickzzDeskConstants.EXIT;
import static com.flickzz.desk.config.FlickzzDeskResponseHandler.handleSuccessResponse;
import static com.flickzz.desk.config.FlickzzDeskSuccessCodes.*;
import static com.flickzz.desk.config.FlickzzDeskUtility.generateLog;
import static com.flickzz.desk.config.FlickzzDeskUtility.getDescription;

@CrossOrigin
@RestController
@RequestMapping("/service")
public class ServiceMasterController {

    private static final Logger log = LoggerFactory.getLogger(ServiceMasterController.class);

    private final ServiceMasterService serviceMasterService;

    public ServiceMasterController(ServiceMasterService serviceMasterService) {
        this.serviceMasterService = serviceMasterService;
    }

    @PostMapping("/create")
    public ResponseEntity<FlickzzDeskResponse> createService(@RequestBody ServiceMasterCreateRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<ServiceMasterVO> response = serviceMasterService.createServices(request);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(CREATE_SUCCESS,
                getDescription(CREATE_SUCCESS.getDescription(), "Service"), response);
    }

    @GetMapping("/list/{companyId}")
    public ResponseEntity<FlickzzDeskResponse> listServices(
            @PathVariable Long companyId,
            @RequestParam(defaultValue = "true") boolean activeOnly) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<ServiceMasterVO> response = serviceMasterService.listServices(companyId, activeOnly);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), "Service"), response);
    }

    @DeleteMapping("/delete/{serviceId}/{companyId}")
    public ResponseEntity<FlickzzDeskResponse> deleteService(@PathVariable Long serviceId, @PathVariable Long companyId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        serviceMasterService.deleteService(serviceId, companyId);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(DELETE_SUCCESS,
                getDescription(DELETE_SUCCESS.getDescription(), "Service"));
    }
}
