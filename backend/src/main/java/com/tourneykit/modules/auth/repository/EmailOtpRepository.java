package com.tourneykit.modules.auth.repository;

import com.tourneykit.modules.auth.entity.EmailOtpVerification;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailOtpRepository extends JpaRepository<EmailOtpVerification, Long> {
    Optional<EmailOtpVerification> findTopByEmailIgnoreCaseOrderByCreatedAtDesc(String email);
}
