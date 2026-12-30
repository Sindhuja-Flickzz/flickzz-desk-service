package com.flickzz.desk.controller;

import com.flickzz.desk.config.FlickzzDeskResponse;
import com.flickzz.desk.service.SkillsService;
import com.flickzz.desk.vo.SkillMasterVO;
import com.flickzz.desk.vo.request.SkillRequestVO;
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
@RequestMapping("/skills")
public class SkillsController {

    private static final Logger log = LoggerFactory.getLogger(SkillsController.class);

    @Autowired
    private SkillsService skillsService;

    @PostMapping("create")
    public ResponseEntity<FlickzzDeskResponse> createSkills(@RequestBody List<SkillRequestVO> request)
            throws Exception {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        List<SkillMasterVO> respVO = skillsService.createSkills(request);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(CREATE_SUCCESS, getDescription(CREATE_SUCCESS.getDescription(), SKILL), respVO);
    }

    @GetMapping("/{skillId}")
    public ResponseEntity<FlickzzDeskResponse> getSkillInfo(@PathVariable String skillId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        SkillMasterVO response = skillsService.getSkillInfo(skillId);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS, getDescription(FETCH_SUCCESS.getDescription(), SKILL), response);
    }

    @PostMapping("/update")
    public ResponseEntity<FlickzzDeskResponse> updateSkill(@RequestBody SkillRequestVO request) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        SkillMasterVO response = skillsService.updateSkill(request);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(UPDATE_SUCCESS, getDescription(UPDATE_SUCCESS.getDescription(), SKILL), response);
    }

    @DeleteMapping("/delete/{skillId}")
    public ResponseEntity<FlickzzDeskResponse> deleteSkill(@PathVariable String skillId, @RequestHeader(value = "x-user-id", required = false) String userId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        skillsService.deleteSkill(skillId, Long.valueOf(userId));

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(DELETE_SUCCESS, getDescription(DELETE_SUCCESS.getDescription(), SKILL));
    }

    @GetMapping("/list/{orgId}")
    public ResponseEntity<FlickzzDeskResponse> getSkillList(@PathVariable String orgId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        List<SkillMasterVO> response = skillsService.getSkillList(orgId, INACTIVE);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS, getDescription(FETCH_SUCCESS.getDescription(), SKILL), response);
    }

    @GetMapping("/active/list/{orgId}")
    public ResponseEntity<FlickzzDeskResponse> getActiveSkillList(@PathVariable String orgId) {
        log.info(generateLog(ENTRY, this.getClass().getName()));

        List<SkillMasterVO> response = skillsService.getSkillList(orgId, ACTIVE);

        log.info(generateLog(EXIT, this.getClass().getName()));
        return handleSuccessResponse(FETCH_SUCCESS, getDescription(FETCH_SUCCESS.getDescription(), SKILL), response);
    }
}
