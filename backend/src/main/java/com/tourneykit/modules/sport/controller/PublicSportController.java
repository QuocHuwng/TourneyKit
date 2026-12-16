package com.tourneykit.modules.sport.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.SportDetailResponse;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.SportFieldTemplateResponse;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.SportSummaryResponse;
import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.service.SportCatalogService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/sports")
@RequiredArgsConstructor
public class PublicSportController {

    private final SportCatalogService sportCatalogService;

    @GetMapping
    public ApiResponse<List<SportSummaryResponse>> listActiveSports() {
        return ApiResponse.ok(sportCatalogService.listActiveSports());
    }

    @GetMapping("/{sportId}")
    public ApiResponse<SportDetailResponse> getSportDetail(@PathVariable Long sportId) {
        return ApiResponse.ok(sportCatalogService.getSportDetail(sportId));
    }

    @GetMapping("/{sportId}/participation-types")
    public ApiResponse<List<ParticipationType>> getParticipationTypes(@PathVariable Long sportId) {
        return ApiResponse.ok(sportCatalogService.getSupportedParticipationTypes(sportId));
    }

    @GetMapping("/{sportId}/field-templates")
    public ApiResponse<List<SportFieldTemplateResponse>> getFieldTemplates(
            @PathVariable Long sportId,
            @RequestParam(required = false) FieldScope scope) {
        return ApiResponse.ok(sportCatalogService.getFieldTemplates(sportId, scope));
    }
}
