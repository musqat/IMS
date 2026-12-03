package com.ims.counterparty.controller;

import com.ims.counterparty.dto.request.CounterpartyRequest;
import com.ims.counterparty.dto.response.CounterpartyResponse;
import com.ims.counterparty.service.CounterpartyService;
import com.ims.global.common.ApiResponse;
import com.ims.partnership.dto.request.InviteRequest;
import com.ims.partnership.dto.response.InviteResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/counterparties")
public class CounterpartyController {

    private final CounterpartyService counterpartyService;

    /** 내 파트너 목록 */
    @GetMapping
    public ResponseEntity<ApiResponse<List<CounterpartyResponse>>> getList(
            @AuthenticationPrincipal Long userId
    ) {
        return ResponseEntity.ok(ApiResponse.success(counterpartyService.getList(userId)));
    }

    /** 이름만으로 파트너 등록 */
    @PostMapping
    public ResponseEntity<ApiResponse<CounterpartyResponse>> create(
            @AuthenticationPrincipal Long userId,
            @RequestBody @Valid CounterpartyRequest request
    ) {
        CounterpartyResponse response = counterpartyService.create(userId, request.name());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    /** 파트너 이름 수정 */
    @PatchMapping("/{counterpartyId}")
    public ResponseEntity<ApiResponse<CounterpartyResponse>> rename(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long counterpartyId,
            @RequestBody @Valid CounterpartyRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                counterpartyService.rename(userId, counterpartyId, request.name())));
    }

    /** 파트너 삭제 */
    @DeleteMapping("/{counterpartyId}")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long counterpartyId
    ) {
        counterpartyService.delete(userId, counterpartyId);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    /** 등록만 파트너에게 회사 코드로 연결 초대 */
    @PostMapping("/{counterpartyId}/invite")
    public ResponseEntity<ApiResponse<InviteResponse>> inviteLink(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long counterpartyId,
            @RequestBody @Valid InviteRequest request
    ) {
        InviteResponse response = counterpartyService.inviteLink(userId, counterpartyId, request.companyCode());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }
}
