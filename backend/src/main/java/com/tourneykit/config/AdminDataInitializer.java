package com.tourneykit.config;

import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminDataInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email:admin@tourneykit.vn}")
    private String adminEmail;

    @Value("${app.admin.password:Admin@123}")
    private String adminPassword;

    @Value("${app.admin.full-name:Quản trị viên TourneyKit}")
    private String adminFullName;

    @Override
    public void run(ApplicationArguments args) {
        String normalized = adminEmail.trim().toLowerCase();
        if (!userRepository.existsByEmailIgnoreCase(normalized)) {
            userRepository.save(User.builder()
                    .email(normalized)
                    .fullName(adminFullName)
                    .passwordHash(passwordEncoder.encode(adminPassword))
                    .systemRole("ADMIN")
                    .active(true)
                    .emailVerified(true)
                    .build());
            log.info("Initialized default ADMIN account: {}", normalized);
        }
    }
}
