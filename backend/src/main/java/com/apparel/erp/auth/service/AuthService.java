package com.apparel.erp.auth.service;

import com.apparel.erp.auth.domain.User;
import com.apparel.erp.auth.dto.LoginRequest;
import com.apparel.erp.auth.dto.LoginResponse;
import com.apparel.erp.auth.dto.UserInfo;
import com.apparel.erp.auth.mapper.UserMapper;
import com.apparel.erp.common.exception.BusinessException;
import com.apparel.erp.common.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final LoginRateLimiter loginRateLimiter;

    public LoginResponse login(LoginRequest request, String clientIp) {
        loginRateLimiter.checkAllowed(clientIp);

        User user = userMapper.findByUsername(request.username().trim()).orElse(null);
        if (user == null
                || !Boolean.TRUE.equals(user.getIsActive())
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginRateLimiter.recordFailure(clientIp);
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "帳號或密碼錯誤，或帳號已停用。");
        }

        loginRateLimiter.reset(clientIp);
        String token = jwtTokenProvider.generateToken(user.getId(), user.getUsername());
        return new LoginResponse(
                token,
                "Bearer",
                jwtTokenProvider.getExpirationSeconds(),
                new UserInfo(user.getId(), user.getUsername(), user.getDisplayName())
        );
    }

    public UserInfo getCurrentUser(Long userId) {
        User user = userMapper.findById(userId)
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "USER_INACTIVE", "使用者不存在或已停用。"));
        return new UserInfo(user.getId(), user.getUsername(), user.getDisplayName());
    }
}
