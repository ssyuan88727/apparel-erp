package com.apparel.erp.auth.service;

import com.apparel.erp.auth.domain.User;
import com.apparel.erp.auth.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bootstraps the initial operator/admin account only when dbo.users is empty.
 * Requires ERP_INIT_ADMIN_USERNAME and ERP_INIT_ADMIN_PASSWORD environment variables.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminInitializer implements ApplicationRunner {

    private static final String ENV_USERNAME = "ERP_INIT_ADMIN_USERNAME";
    private static final String ENV_PASSWORD = "ERP_INIT_ADMIN_PASSWORD";

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(ApplicationArguments args) {
        if (userMapper.countUsers() > 0) {
            return;
        }

        String username = environment.getProperty(ENV_USERNAME);
        String password = environment.getProperty(ENV_PASSWORD);

        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "dbo.users is empty. Environment variables ERP_INIT_ADMIN_USERNAME and "
                            + "ERP_INIT_ADMIN_PASSWORD must be provided to initialize the admin account."
            );
        }

        User admin = new User();
        admin.setUsername(username.trim());
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setDisplayName("系統管理員");
        admin.setIsActive(true);
        userMapper.insert(admin);
        log.info("Initialized initial admin user: {}", admin.getUsername());
    }
}
