package com.tourneykit.modules.sport.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.CreateSportRequest;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.SportDetailResponse;
import com.tourneykit.modules.sport.service.SportCatalogService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/sports")
@RequiredArgsConstructor
public class AdminSportController {

    private final SportCatalogService sportCatalogService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SportDetailResponse> createSport(@Valid @RequestBody CreateSportRequest request) {
        return ApiResponse.ok("Đã thêm môn thể thao mới", sportCatalogService.createSport(request));
    }
}
