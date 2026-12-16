package com.tourneykit.modules.ai.repository;

import com.tourneykit.modules.ai.entity.AiUsage;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiUsageRepository extends JpaRepository<AiUsage, Long> {
    List<AiUsage> findTop100ByOrderByCreatedAtDesc();
}
