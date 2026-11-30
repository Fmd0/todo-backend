package org.example.todobackend.module.user.service;

import org.example.todobackend.module.user.dto.AuthResponse;
import org.example.todobackend.module.user.dto.LoginRequest;
import org.example.todobackend.module.user.dto.RegisterRequest;
import org.example.todobackend.module.user.dto.UpdateProfileRequest;
import org.example.todobackend.module.user.dto.UserResponse;

public interface UserService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    UserResponse getCurrentUser(String userId);

    UserResponse updateCurrentUser(String userId, UpdateProfileRequest request);

    void lockUser(String userId);
}
