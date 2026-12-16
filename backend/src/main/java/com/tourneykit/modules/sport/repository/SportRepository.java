package com.tourneykit.modules.sport.repository;

import com.tourneykit.modules.sport.entity.Sport;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SportRepository extends JpaRepository<Sport, Long> {
    List<Sport> findByActiveTrueOrderByIdAsc();
    Optional<Sport> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCase(String code);
}
