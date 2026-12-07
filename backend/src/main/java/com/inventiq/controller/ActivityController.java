package com.inventiq.controller;

import com.inventiq.dto.ActivityDto;
import com.inventiq.dto.ActivityRequest;
import com.inventiq.dto.BulkDeleteRequest;
import com.inventiq.dto.MessageResponse;
import com.inventiq.security.SecurityUtils;
import com.inventiq.service.ActivityService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/activities")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public ResponseEntity<List<ActivityDto>> getActivities(@RequestParam(required = false) String search) {
        return ResponseEntity.ok(activityService.getActivities(SecurityUtils.getCurrentUserId(), search));
    }

    @PostMapping
    public ResponseEntity<ActivityDto> createActivity(@Valid @RequestBody ActivityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(activityService.createActivity(SecurityUtils.getCurrentUserId(), request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<MessageResponse> deleteSingle(@PathVariable String id) {
        activityService.deleteSingle(SecurityUtils.getCurrentUserId(), id);
        return ResponseEntity.ok(new MessageResponse("Activity record deleted"));
    }

    @DeleteMapping("/bulk")
    public ResponseEntity<MessageResponse> deleteBulk(@Valid @RequestBody BulkDeleteRequest request) {
        activityService.deleteBulk(SecurityUtils.getCurrentUserId(), request.ids());
        return ResponseEntity.ok(new MessageResponse("Selected activity records deleted"));
    }

    @DeleteMapping
    public ResponseEntity<MessageResponse> clearAll() {
        activityService.clearAll(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(new MessageResponse("All activity history cleared"));
    }
}
