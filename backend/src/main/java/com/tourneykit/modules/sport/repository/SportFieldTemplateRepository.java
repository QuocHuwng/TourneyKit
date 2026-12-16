package com.tourneykit.modules.sport.repository;

import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.SportFieldTemplate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SportFieldTemplateRepository extends JpaRepository<SportFieldTemplate, Long> {
    List<SportFieldTemplate> findBySportIdAndActiveTrueOrderByScopeAscDisplayOrderAscIdAsc(Long sportId);
    List<SportFieldTemplate> findBySportIdOrderByScopeAscDisplayOrderAscIdAsc(Long sportId);
    Optional<SportFieldTemplate> findBySportIdAndScopeAndFieldKey(Long sportId, FieldScope scope, String fieldKey);
}
