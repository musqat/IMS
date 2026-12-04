import { useQuery } from '@tanstack/react-query';
import { inventoryApi } from '@/lib/api/inventory';
import { INVENTORY_PAGE_SIZE } from '@/lib/constants';

export const inventoryKeys = {
  all: () => ['inventories'] as const,
  list: (warehouseId: number, keyword?: string) =>
    [...inventoryKeys.all(), warehouseId, keyword ?? ''] as const,
  // 같은 품목 이력을 화면마다 다른 크기로 조회. 크기가 키에 없으면 먼저 받은 결과를 서로 재사용
  history: (warehouseId: number, itemId: number, size: number) =>
    [...inventoryKeys.all(), warehouseId, itemId, 'history', size] as const,
  maxProducible: (warehouseId: number, itemId: number) =>
    [...inventoryKeys.all(), warehouseId, itemId, 'max'] as const,
  shortage: (warehouseId: number) =>
    [...inventoryKeys.all(), warehouseId, 'shortage'] as const,
  depletion: (warehouseId: number, from: string, to: string) =>
    [...inventoryKeys.all(), warehouseId, 'depletion', from, to] as const,
  counterpartySummary: (warehouseId: number, from: string, to: string) =>
    [...inventoryKeys.all(), warehouseId, 'counterparty-summary', from, to] as const,
};

export function useInventories(warehouseId: number, keyword?: string) {
  return useQuery({
    queryKey: inventoryKeys.list(warehouseId, keyword),
    queryFn: () => inventoryApi.getList(warehouseId, keyword, 0, INVENTORY_PAGE_SIZE),
    enabled: !!warehouseId,
    select: (page) => page.content,
  });
}

export function useInventoryHistory(warehouseId: number, itemId: number) {
  return useQuery({
    queryKey: inventoryKeys.history(warehouseId, itemId, INVENTORY_PAGE_SIZE),
    queryFn: () => inventoryApi.getHistory(warehouseId, itemId, 0, INVENTORY_PAGE_SIZE),
    enabled: itemId > 0,
    select: (page) => page.content,
  });
}

export function useMaxProducible(warehouseId: number, itemId: number, enabled = false) {
  return useQuery({
    queryKey: inventoryKeys.maxProducible(warehouseId, itemId),
    queryFn: () => inventoryApi.getMaxProducible(warehouseId, itemId),
    enabled: enabled && !!warehouseId && itemId > 0,
  });
}

export function useShortageAnalysis(warehouseId: number) {
  return useQuery({
    queryKey: inventoryKeys.shortage(warehouseId),
    queryFn: () => inventoryApi.getShortageAnalysis(warehouseId),
    enabled: !!warehouseId,
  });
}

/**
 * 재고 소진 예측
 * - 기간이 키에 들어간다. 빠지면 날짜를 바꿔도 이전 결과가 그대로 보인다
 */
export function useDepletion(warehouseId: number, from: string, to: string) {
  return useQuery({
    queryKey: inventoryKeys.depletion(warehouseId, from, to),
    queryFn: () => inventoryApi.getDepletion(warehouseId, from, to),
    enabled: !!warehouseId && !!from && !!to,
  });
}

/** 파트너별 입출고 집계 */
export function useCounterpartySummary(warehouseId: number, from: string, to: string) {
  return useQuery({
    queryKey: inventoryKeys.counterpartySummary(warehouseId, from, to),
    queryFn: () => inventoryApi.getCounterpartySummary(warehouseId, from, to),
    enabled: !!warehouseId && !!from && !!to,
  });
}
