package com.inventiq.service;

import com.inventiq.dto.ActivityDto;
import com.inventiq.dto.ActivityRequest;
import com.inventiq.entity.Activity;
import com.inventiq.entity.User;
import com.inventiq.exception.ResourceNotFoundException;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.ActivityRepository;
import com.inventiq.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityService {

    private final ActivityRepository activityRepository;
    private final UserRepository userRepository;
    private final EntityMapper mapper;

    public ActivityService(ActivityRepository activityRepository, UserRepository userRepository, EntityMapper mapper) {
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<ActivityDto> getActivities(String userId, String search) {
        List<Activity> results = (search != null && !search.isBlank())
                ? activityRepository.searchByUser(userId, search.trim())
                : activityRepository.findAllByUser_IdOrderByTimestampDesc(userId);
        return results.stream().map(mapper::toActivityDto).toList();
    }

    @Transactional
    public ActivityDto createActivity(String userId, ActivityRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Activity saved = log(
                user,
                request.type(),
                request.title(),
                request.description(),
                request.severity() != null ? request.severity() : "info"
        );
        return mapper.toActivityDto(saved);
    }

    @Transactional
    public Activity log(User user, String type, String title, String description, String severity) {
        Activity activity = new Activity();
        activity.setUser(user);
        activity.setType(type);
        activity.setTitle(title);
        activity.setDescription(description);
        activity.setSeverity(severity != null ? severity : "info");
        activity.setTimestamp(Instant.now());
        return activityRepository.save(activity);
    }

    @Transactional
    public void deleteSingle(String userId, String id) {
        Activity activity = activityRepository.findByIdAndUser_Id(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Activity log not found"));
        activityRepository.delete(activity);
    }

    @Transactional
    public void deleteBulk(String userId, List<String> ids) {
        activityRepository.deleteAllByIdInAndUser_Id(ids, userId);
    }

    @Transactional
    public void clearAll(String userId) {
        activityRepository.deleteAllByUser_Id(userId);
    }
}
