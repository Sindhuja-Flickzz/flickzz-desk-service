package com.flickzz.desk.controller;

import com.flickzz.desk.config.FlickzzDeskResponse;
import com.flickzz.desk.service.RoleService;
import com.flickzz.desk.vo.RoleMasterVO;
import com.flickzz.desk.vo.request.RoleRequestVO;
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
@RequestMapping("/roles")
public class RoleController {

    private static final Logger log = LoggerFactory.getLogger(RoleController.class);

    @Autowired
    private RoleService roleService;

    @PostMapping("/create")
    public ResponseEntity<FlickzzDeskResponse> createRoles(@RequestBody RoleRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<RoleMasterVO> response = roleService.createRoles(request);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(CREATE_SUCCESS,
                getDescription(CREATE_SUCCESS.getDescription(), ROLE), response);
    }

    @GetMapping("/list/{orgId}")
    public ResponseEntity<FlickzzDeskResponse> listRoles(@PathVariable Long orgId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<RoleMasterVO> response = roleService.listRoles(orgId, INACTIVE);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), ROLE), response);
    }

    @GetMapping("/active/list/{orgId}")
    public ResponseEntity<FlickzzDeskResponse> listActiveRoles(@PathVariable Long orgId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        List<RoleMasterVO> response = roleService.listRoles(orgId, ACTIVE);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS,
                getDescription(FETCH_SUCCESS.getDescription(), ROLE), response);
    }

    @DeleteMapping("/delete/{roleId}/{orgId}")
    public ResponseEntity<FlickzzDeskResponse> deleteRole(
            @PathVariable Long roleId,
            @PathVariable Long orgId,
            @RequestHeader(value = "x-user-id", required = false) Long userId,
            @RequestHeader(value = "x-user-admin", required = false, defaultValue = "false") Boolean isUserAdmin) {
        log.info(generateLog(ENTRY, this.getClass().getName()));
        roleService.deleteRole(roleId, orgId, userId, isUserAdmin);
        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(DELETE_SUCCESS,
                getDescription(DELETE_SUCCESS.getDescription(), ROLE));
    }
}
