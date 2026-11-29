package com.ims.warehouse.dto.response;

import com.ims.warehouse.entity.WarehouseShareHistory;

import java.time.LocalDateTime;

public record WarehouseShareHistoryResponse(
        Long id,
        String targetCompanyName,
        String targetCompanyCode,
        String action,
        String permission,
        String actorCompanyName,
        LocalDateTime createdAt
) {
    public static WarehouseShareHistoryResponse from(WarehouseShareHistory history) {
        return new WarehouseShareHistoryResponse(
                history.getId(),
                history.getTarget().getCompanyName(),
                history.getTarget().getCompanyCode(),
                history.getAction().name(),
                history.getPermission().name(),
                history.getActor().getCompanyName(),
                history.getCreatedAt()
        );
    }
}
