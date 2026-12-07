package com.inventiq.service;

import com.inventiq.dto.UpdateRoleRequest;
import com.inventiq.dto.UpdateUserRequest;
import com.inventiq.dto.UserDto;
import com.inventiq.entity.User;
import com.inventiq.exception.DuplicateResourceException;
import com.inventiq.exception.ResourceNotFoundException;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.UserRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final EntityMapper mapper;

    public UserService(UserRepository userRepository, EntityMapper mapper) {
        this.userRepository = userRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public UserDto getProfile(String userId) {
        User user = findEntity(userId);
        return mapper.toUserDto(user);
    }

    @Transactional
    public UserDto updateProfile(String userId, UpdateUserRequest request) {
        User user = findEntity(userId);

        if (request.name() != null && !request.name().isBlank()) {
            user.setName(request.name().trim());
        }
        if (request.email() != null && !request.email().isBlank()) {
            String newEmail = request.email().trim().toLowerCase();
            if (!newEmail.equalsIgnoreCase(user.getEmail()) && userRepository.existsByEmailIgnoreCase(newEmail)) {
                throw new DuplicateResourceException("Email is already in use by another account");
            }
            user.setEmail(newEmail);
        }
        if (request.avatar() != null) {
            user.setAvatar(request.avatar().trim());
        }

        return mapper.toUserDto(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public List<UserDto> listAllUsers() {
        return userRepository.findAll().stream()
                .map(mapper::toUserDto)
                .toList();
    }

    @Transactional
    public UserDto updateRole(String targetUserId, UpdateRoleRequest request) {
        User user = findEntity(targetUserId);
        user.setRole(request.role().trim().toUpperCase());
        return mapper.toUserDto(userRepository.save(user));
    }

    public User findEntity(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
