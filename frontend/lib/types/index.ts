// 백엔드 ApiResponse<T> 래퍼
export interface ApiResponse<T> {
  /** 실패 응답에만 실린다. ErrorCode의 enum 이름 */
  code: string | null;
  message: string;
  data: T;
}

/**
 * 화면이 분기에 쓰는 에러 코드
 */
export type ErrorCodeName =
  | 'WAREHOUSE_HAS_INVENTORY'
  | 'WAREHOUSE_HAS_PRODUCTION';

// 백엔드 Page<T> (Spring Pageable)
export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface LoginResponse {
  accessToken: string;
  refreshToken: string;
}

export interface UserResponse {
  id: number;
  email: string;
  companyName: string;
  companyCode: string;
}

export interface InviteResponse {
  partnershipId: number;
  inviteToken: string;
}

export interface PartnershipResponse {
  id: number;
  mainId: number;
  mainCompanyName: string;
  mainCompanyCode: string;
  subId: number;
  subCompanyName: string;
  subCompanyCode: string;
  status: 'PENDING' | 'ACCEPTED';
  acceptedAt: string | null;
  /** PENDING 초대의 만료 시각. 수락된 초대와 TTL 이전 데이터는 null */
  inviteExpiresAt: string | null;
}

/** 파트너 목록의 한 줄. 연결됨이 아니면 회사 정보와 파트너십 ID는 null */
export interface CounterpartyResponse {
  id: number;
  name: string;
  linked: boolean;
  linkedCompanyName: string | null;
  linkedCompanyCode: string | null;
  partnershipId: number | null;
}

/** 입출고 창의 입고처 · 출고처 선택지 */
export interface CounterpartyOptionResponse {
  id: number;
  name: string;
}

/** 입출고에 적는 상대. 목록에서 고른 줄이면 id, 목록에 없는 이름이면 name */
export interface MovementCounterparty {
  id?: number;
  name?: string;
}

export interface WarehouseResponse {
  id: number;
  name: string;
  location: string;
  ownerId: number;
  ownerCompanyName: string;
  /** false면 비활성 창고. 목록에서 숨겨지고 쓰기가 막히되 상세 조회는 가능하다 */
  active: boolean;
  createdAt: string;
}

export interface WarehouseShareResponse {
  id: number;
  warehouseId: number;
  warehouseName: string;
  warehouseLocation: string;
  ownerId: number;
  ownerCompanyName: string;
  sharedWithId: number;
  sharedWithCompanyName: string;
  sharedWithCompanyCode: string;
  permission: 'VIEW' | 'FULL';
}

/** 공유 권한 변경 종류. PARTNERSHIP_ENDED는 파트너 해제로 함께 회수된 경우 */
export type ShareAction = 'GRANT' | 'CHANGE' | 'REVOKE' | 'PARTNERSHIP_ENDED';

export interface WarehouseShareHistoryResponse {
  id: number;
  targetCompanyName: string;
  targetCompanyCode: string;
  action: ShareAction;
  /** 부여 · 변경은 새 권한, 회수는 잃은 권한 */
  permission: 'VIEW' | 'FULL';
  actorCompanyName: string;
  createdAt: string;
}

export type ItemType = 'PRODUCT' | 'SEMI' | 'PART';

export interface InventoryResponse {
  id: number;
  warehouseId: number;
  itemId: number;
  itemCode: string;
  itemName: string;
  itemType: ItemType;
  quantity: number;
  safetyStock: number;
  warning: string | null;
}

export type InventoryHistoryType = 'IN' | 'OUT' | 'ADJUSTMENT' | 'PRODUCTION_DEDUCTION';

export interface PartShortageDto {
  partId: number;
  partCode: string;
  partName: string;
  requiredPerUnit: number;
  currentStock: number;
}

export interface ShortageItemResponse {
  itemId: number;
  itemCode: string;
  itemName: string;
  shortages: PartShortageDto[];
}

export interface InventoryHistoryResponse {
  id: number;
  type: InventoryHistoryType;
  delta: number;
  memo: string | null;
  createdAt: string;
  /** 입고처 · 출고처. 창고 소유자가 부르는 이름, 없으면 null */
  counterpartyId: number | null;
  counterpartyName: string | null;
}

export interface InventoryExportRow {
  itemCode: string;
  itemName: string;
  type: InventoryHistoryType;
  delta: number;
  date: string; // 'YYYY-MM-DD'
  counterpartyName: string | null;
}

export interface MaxProducibleResponse {
  itemId: number;
  itemName: string;
  /** BOM이 없으면 차감할 부품이 없다는 뜻이라 null(제한 없음)이 온다 */
  maxQuantity: number | null;
}

export interface ItemResponse {
  id: number;
  itemCode: string;
  name: string;
  type: ItemType;
  description: string | null;
}

export interface BomResponse {
  id: number;
  parentItemId: number;
  parentItemCode: string;
  parentItemName: string;
  childItemId: number;
  childItemCode: string;
  childItemName: string;
  quantity: number;
}

export type ProductionStatus = 'PENDING' | 'SETTLED' | 'CANCELLED';

export interface ProductionCounts {
  pending: number;
  settled: number;
  cancelled: number;
  anomaly: number;
  total: number; // pending + settled + cancelled
}
export type SettlementResult = 'SUCCESS' | 'ANOMALY' | 'FAILED';

export interface SettlementResponse {
  id: number;
  result: SettlementResult;
  anomalyDetail: string | null;
  memo: string | null;
  settledAt: string;
}

export interface ProductionResponse {
  id: number;
  warehouseId: number;
  itemId: number;
  itemName: string;
  quantity: number;
  status: ProductionStatus;
  settlement: SettlementResponse | null;
  createdAt: string;
}

/**
 * 소유 창고와 공유받은 창고를 한 목록으로 다루기 위한 뷰 모델.
 * 두 API의 응답 형태가 달라(WarehouseResponse / WarehouseShareResponse)
 * 화면에서 매번 분기하지 않도록 공통 필드만 추린다.
 */
export interface AccessibleWarehouse {
  id: number;
  name: string;
  location: string;
  ownerId: number;
  ownerCompanyName: string;
  /** 공유받은 창고면 true. 소유 창고는 false */
  isShared: boolean;
  /** 소유 창고는 항상 FULL로 취급한다 */
  permission: 'VIEW' | 'FULL';
}

export interface StockDepletionRow {
  itemId: number;
  itemCode: string;
  itemName: string;
  currentStock: number;
  safetyStock: number;
  totalOutbound: number;
  monthlyAverage: number;
  /** 기간 내 소진이 없으면 null. 0으로 오해하면 "곧 소진"으로 읽힌다 */
  monthsRemaining: number | null;
}

/** 파트너 하나의 기간 내 입고 · 출고 합계. 상대 없이 기록한 입출고를 묶은 줄은 id · 이름이 null */
export interface CounterpartySummaryRow {
  counterpartyId: number | null;
  counterpartyName: string | null;
  inbound: number;
  outbound: number;
  count: number;
}

export interface StockDepletionResponse {
  warehouseId: number;
  warehouseName: string;
  from: string;
  to: string;
  months: number;
  rows: StockDepletionRow[];
}
