package com.ims.counterparty.controller;

import com.ims.counterparty.dto.response.CounterpartyOptionResponse;
import com.ims.counterparty.service.CounterpartyService;
import com.ims.global.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/warehouses/{warehouseId}/counterparties")
public class WarehouseCounterpartyController {

    private final CounterpartyService counterpartyService;

    /** 이 창고의 입출고에 고를 수 있는 입고처 · 출고처 */
    @GetMapping
    public ResponseEntity<ApiResponse<List<CounterpartyOptionResponse>>> getOptions(
            @PathVariable Long warehouseId,
            @AuthenticationPrincipal Long userId
    ) {
        return ResponseEntity.ok(ApiResponse.success(counterpartyService.getOptions(userId, warehouseId)));
    }
}
