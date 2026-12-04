import { apiClient, unwrapAs } from './client';
import { withIdempotencyKey } from './idempotency';
import type { CounterpartySummaryRow, MovementCounterparty, InventoryResponse, InventoryHistoryResponse, InventoryExportRow, InventoryHistoryType, MaxProducibleResponse, ShortageItemResponse, StockDepletionResponse, Page } from '../types';

/** 입고 · 출고 본문. 상대는 고른 줄의 ID나 새 이름 중 하나만 */
function movementBody(quantity: number, memo?: string, counterparty?: MovementCounterparty) {
  return { quantity, memo, counterpartyId: counterparty?.id, counterpartyName: counterparty?.name };
}

export const inventoryApi = {
  getList: (warehouseId: number, keyword?: string, page = 0, size = 20): Promise<Page<InventoryResponse>> =>
    apiClient.get(`/warehouses/${warehouseId}/inventories`, {
      params: { keyword, page, size },
    }).then(unwrapAs<Page<InventoryResponse>>()),

  create: (warehouseId: number, itemId: number, quantity: number, safetyStock: number, idempotencyKey?: string): Promise<InventoryResponse> =>
    apiClient.post(`/warehouses/${warehouseId}/inventories`, { itemId, quantity, safetyStock }, withIdempotencyKey(idempotencyKey)).then(unwrapAs<InventoryResponse>()),

  stockIn: (warehouseId: number, itemId: number, quantity: number, memo?: string, idempotencyKey?: string, counterparty?: MovementCounterparty): Promise<InventoryResponse> =>
    apiClient.post(`/warehouses/${warehouseId}/inventories/${itemId}/in`, movementBody(quantity, memo, counterparty), withIdempotencyKey(idempotencyKey)).then(unwrapAs<InventoryResponse>()),

  stockOut: (warehouseId: number, itemId: number, quantity: number, memo?: string, idempotencyKey?: string, counterparty?: MovementCounterparty): Promise<InventoryResponse> =>
    apiClient.post(`/warehouses/${warehouseId}/inventories/${itemId}/out`, movementBody(quantity, memo, counterparty), withIdempotencyKey(idempotencyKey)).then(unwrapAs<InventoryResponse>()),

  adjust: (warehouseId: number, itemId: number, quantity: number, memo?: string, idempotencyKey?: string): Promise<InventoryResponse> =>
    apiClient.put(`/warehouses/${warehouseId}/inventories/${itemId}/adjust`, { quantity, memo }, withIdempotencyKey(idempotencyKey)).then(unwrapAs<InventoryResponse>()),

  getHistory: (warehouseId: number, itemId: number, page = 0, size = 20): Promise<Page<InventoryHistoryResponse>> =>
    apiClient.get(`/warehouses/${warehouseId}/inventories/${itemId}/history`, {
      params: { page, size },
    }).then(unwrapAs<Page<InventoryHistoryResponse>>()),

  getMaxProducible: (warehouseId: number, itemId: number): Promise<MaxProducibleResponse> =>
    apiClient.get(`/warehouses/${warehouseId}/inventories/${itemId}/max-producible`).then(unwrapAs<MaxProducibleResponse>()),

  updateSafetyStock: (warehouseId: number, itemId: number, safetyStock: number): Promise<InventoryResponse> =>
    apiClient.patch(`/warehouses/${warehouseId}/inventories/${itemId}/safety-stock`, { safetyStock }).then(unwrapAs<InventoryResponse>()),

  /** 창고 전체 이력 조회 (피벗 Export용) */
  getWarehouseHistory: (
    warehouseId: number,
    types: InventoryHistoryType[],
    from: string,
    to: string,
  ): Promise<InventoryExportRow[]> =>
    apiClient.get(`/warehouses/${warehouseId}/inventories/histories`, {
      params: { types, from, to },
    }).then(unwrapAs<InventoryExportRow[]>()),

  getDepletion: (warehouseId: number, from: string, to: string): Promise<StockDepletionResponse> =>
    apiClient.get(`/warehouses/${warehouseId}/inventories/depletion`, { params: { from, to } })
      .then(unwrapAs<StockDepletionResponse>()),

  /** 창고의 입출고를 상대 파트너별로 합산 */
  getCounterpartySummary: (warehouseId: number, from: string, to: string): Promise<CounterpartySummaryRow[]> =>
    apiClient.get(`/warehouses/${warehouseId}/inventories/counterparty-summary`, { params: { from, to } })
      .then(unwrapAs<CounterpartySummaryRow[]>()),

  getShortageAnalysis: (warehouseId: number): Promise<ShortageItemResponse[]> =>
    apiClient.get(`/warehouses/${warehouseId}/inventories/shortage-analysis`)
      .then(unwrapAs<ShortageItemResponse[]>()),
};
