package com.ims.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // global
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT, "이미 존재하는 리소스입니다."),
    REFERENCED_RESOURCE(HttpStatus.CONFLICT, "다른 데이터가 참조하고 있어 처리할 수 없습니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 토큰입니다."),
    EXPIRED_TOKEN(HttpStatus.UNAUTHORIZED, "만료된 토큰입니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "리소스를 찾을 수 없습니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다."),

    // user
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 사용 중인 이메일입니다."),
    LOGIN_ATTEMPTS_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "로그인 시도가 너무 많습니다. 10분 후 다시 시도하세요."),
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    INVALID_PASSWORD(HttpStatus.UNAUTHORIZED, "현재 비밀번호가 올바르지 않습니다."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 사용자입니다."),
    SAME_AS_CURRENT_PASSWORD(HttpStatus.BAD_REQUEST, "새 비밀번호는 현재 비밀번호와 달라야 합니다."),

    // partnership
    INVALID_INVITE_TOKEN(HttpStatus.BAD_REQUEST, "유효하지 않은 초대 토큰입니다."),
    EXPIRED_INVITE_TOKEN(HttpStatus.BAD_REQUEST, "만료된 초대입니다. 다시 초대를 요청하세요."),
    ALREADY_ACCEPTED(HttpStatus.CONFLICT, "이미 수락된 초대입니다."),
    DUPLICATE_PARTNERSHIP(HttpStatus.CONFLICT, "이미 존재하는 파트너십입니다."),
    SELF_INVITE(HttpStatus.BAD_REQUEST, "자기 자신을 초대할 수 없습니다."),
    NOT_PARTNER(HttpStatus.FORBIDDEN, "파트너 관계인 회사에게만 창고를 공유할 수 있습니다."),
    PARTNERSHIP_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 파트너십입니다."),
    PARTNERSHIP_NOT_ACCEPTED(HttpStatus.BAD_REQUEST, "수락된 파트너십에만 가능한 작업입니다."),

    // counterparty
    COUNTERPARTY_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 파트너입니다."),
    DUPLICATE_COUNTERPARTY_NAME(HttpStatus.CONFLICT, "이미 같은 이름의 파트너가 있습니다."),
    COUNTERPARTY_LINKED(HttpStatus.CONFLICT, "연결된 파트너는 삭제할 수 없습니다. 먼저 파트너십을 해제하세요."),
    COUNTERPARTY_ALREADY_LINKED(HttpStatus.CONFLICT, "이미 연결된 파트너입니다."),
    COUNTERPARTY_COMPANY_TAKEN(HttpStatus.CONFLICT, "이미 다른 파트너 항목에 연결된 회사입니다."),
    COUNTERPARTY_IN_USE(HttpStatus.CONFLICT, "입출고 이력이 있는 파트너는 삭제할 수 없습니다."),
    INVALID_COUNTERPARTY_CHOICE(HttpStatus.BAD_REQUEST, "입고처 · 출고처는 목록에서 고르거나 새 이름을 적는 것 중 하나만 할 수 있습니다."),

    // warehouse
    WAREHOUSE_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 창고입니다."),
    WAREHOUSE_NOT_OWNED(HttpStatus.FORBIDDEN, "해당 창고를 소유하고 있지 않습니다."),
    WAREHOUSE_SHARE_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 창고 공유입니다."),
    WAREHOUSE_ACCESS_DENIED(HttpStatus.FORBIDDEN, "해당 창고에 대한 접근 권한이 없습니다."),
    WAREHOUSE_HAS_INVENTORY(HttpStatus.CONFLICT, "재고가 남아 있어 창고를 삭제할 수 없습니다."),
    WAREHOUSE_HAS_PRODUCTION(HttpStatus.CONFLICT, "생산 기록이 있어 창고를 삭제할 수 없습니다."),
    WAREHOUSE_INACTIVE(HttpStatus.CONFLICT, "비활성화된 창고입니다. 활성화해야 사용할 수 있습니다."),
    WAREHOUSE_HAS_PENDING_PRODUCTION(HttpStatus.CONFLICT, "진행 중인 생산 기록이 있어 비활성화할 수 없습니다. 취소하거나 결산한 뒤 비활성화하세요."),

    // item
    ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 품목입니다."),
    DUPLICATE_ITEM_CODE(HttpStatus.CONFLICT, "이미 사용 중인 품목 코드입니다."),
    ITEM_NOT_OWNED(HttpStatus.FORBIDDEN, "해당 품목에 대한 권한이 없습니다."),
    ITEM_IN_USE_BY_BOM(HttpStatus.CONFLICT, "BOM에 등록된 품목은 삭제할 수 없습니다."),
    ITEM_HAS_INVENTORY(HttpStatus.CONFLICT, "재고가 남아 있어 품목을 삭제할 수 없습니다."),
    ITEM_HAS_PRODUCTION(HttpStatus.CONFLICT, "생산 기록이 있어 품목을 삭제할 수 없습니다."),

    // bom
    BOM_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 BOM입니다."),
    DUPLICATE_BOM(HttpStatus.CONFLICT, "이미 등록된 BOM 관계입니다."),
    BOM_CIRCULAR_REFERENCE(HttpStatus.BAD_REQUEST, "BOM 순환 참조가 발생합니다."),
    BOM_SELF_REFERENCE(HttpStatus.BAD_REQUEST, "자기 자신을 하위 품목으로 등록할 수 없습니다."),
    BOM_DEPTH_EXCEEDED(HttpStatus.BAD_REQUEST, "BOM 구조가 허용 깊이(20단계)를 초과하였습니다."),

    // inventory
    INVENTORY_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 재고 항목입니다."),
    DUPLICATE_INVENTORY(HttpStatus.CONFLICT, "해당 창고에 이미 등록된 품목입니다."),
    INSUFFICIENT_STOCK(HttpStatus.BAD_REQUEST, "재고가 부족합니다."),
    INVALID_QUANTITY(HttpStatus.BAD_REQUEST, "수량은 0 이상이어야 합니다."),
    INVALID_DATE_RANGE(HttpStatus.BAD_REQUEST, "시작일이 종료일보다 클 수 없습니다."),
    DATE_RANGE_TOO_LARGE(HttpStatus.BAD_REQUEST, "조회 기간은 최대 1년입니다."),

    // production
    PRODUCTION_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 생산 기록입니다."),
    PRODUCTION_NOT_CANCELLABLE(HttpStatus.BAD_REQUEST, "취소할 수 없는 생산 기록입니다."),
    PRODUCTION_NOT_MODIFIABLE(HttpStatus.BAD_REQUEST, "PENDING 상태의 생산 기록만 수정할 수 있습니다."),
    PRODUCTION_ALREADY_SETTLED(HttpStatus.CONFLICT, "이미 결산된 생산 기록입니다."),
    PRODUCTION_NOT_SETTLED(HttpStatus.BAD_REQUEST, "결산이 완료된 생산 기록이 아닙니다."),
    SETTLEMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 결산 기록입니다."),

    // 의존성
    DEPENDENCY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "데이터베이스 또는 캐시에 연결할 수 없습니다."),

    // 멱등성
    INVALID_IDEMPOTENCY_KEY(HttpStatus.BAD_REQUEST, "요청 키가 너무 깁니다."),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.CONFLICT, "이미 다른 요청에 쓴 요청 키입니다."),
    IDEMPOTENCY_RESPONSE_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "요청 결과를 처리하지 못했습니다.");

    private final HttpStatus status;
    private final String message;
}
