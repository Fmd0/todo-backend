package org.example.todobackend.module.user.service;

import org.example.todobackend.module.user.dto.AuthResponse;
import org.example.todobackend.module.user.dto.LoginRequest;
import org.example.todobackend.module.user.dto.RegisterRequest;
import org.example.todobackend.module.user.dto.UpdateProfileRequest;
import org.example.todobackend.module.user.dto.UserResponse;

/**
 * 用户模块业务接口。
 */
public interface UserService {

    /**
     * 注册并立即登录。
     */
    AuthResponse register(RegisterRequest request);

    /**
     * 用户名密码登录。
     */
    AuthResponse login(LoginRequest request);

    /**
     * 获取令牌对应的当前用户。
     */
    UserResponse getCurrentUser(String userId);

    /**
     * 更新当前用户的昵称或头像。
     */
    UserResponse updateCurrentUser(String userId, UpdateProfileRequest request);

    /**
     * 在当前事务内锁定用户行，供积分等需要按用户串行化的模块使用。
     *
     * <p>调用方必须已经处于事务中；用户不存在时抛出 401。</p>
     */
    void lockUser(String userId);
}
