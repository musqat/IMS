import { useMutation, useQueryClient } from '@tanstack/react-query';
import { inventoryApi } from '@/lib/api/inventory';
import { inventoryKeys } from '../queries/useInventories';
import { counterpartyKeys } from '../queries/useCounterparties';
import type { MovementCounterparty } from '@/lib/types';
import { getApiError } from '@/lib/api/client';
import { useIdempotencyKeys } from '../useIdempotencyKeys';
import { toast } from 'sonner';

/** 입고 · 출고 한 건. 상대는 고른 줄이나 새 이름, 없으면 상대 없는 입출고 */
interface MovementInput {
  itemId: number;
  quantity: number;
  memo?: string;
  counterparty?: MovementCounterparty;
}

export function useStockIn(warehouseId: number) {
  const qc = useQueryClient();
  const keys = useIdempotencyKeys();
  return useMutation({
    mutationFn: ({ itemId, quantity, memo, counterparty }: MovementInput) =>
      inventoryApi.stockIn(warehouseId, itemId, quantity, memo,
        keys.keyFor({ warehouseId, itemId, quantity, memo, counterparty }), counterparty),
    onSuccess: () => {
      keys.clear();
      qc.invalidateQueries({ queryKey: counterpartyKeys.all() });
      qc.invalidateQueries({ queryKey: inventoryKeys.list(warehouseId) });
      toast.success('입고 처리되었습니다.');
    },
    onError: (error) => toast.error(getApiError(error, '입고 처리에 실패했습니다.')),
  });
}

export function useStockOut(warehouseId: number) {
  const qc = useQueryClient();
  const keys = useIdempotencyKeys();
  return useMutation({
    mutationFn: ({ itemId, quantity, memo, counterparty }: MovementInput) =>
      inventoryApi.stockOut(warehouseId, itemId, quantity, memo,
        keys.keyFor({ warehouseId, itemId, quantity, memo, counterparty }), counterparty),
    onSuccess: () => {
      keys.clear();
      qc.invalidateQueries({ queryKey: counterpartyKeys.all() });
      qc.invalidateQueries({ queryKey: inventoryKeys.list(warehouseId) });
      toast.success('출고 처리되었습니다.');
    },
    onError: (error) => toast.error(getApiError(error, '출고 처리에 실패했습니다.')),
  });
}

export function useAdjust(warehouseId: number) {
  const qc = useQueryClient();
  const keys = useIdempotencyKeys();
  return useMutation({
    mutationFn: ({ itemId, quantity, memo }: { itemId: number; quantity: number; memo?: string }) =>
      inventoryApi.adjust(warehouseId, itemId, quantity, memo, keys.keyFor({ warehouseId, itemId, quantity, memo })),
    onSuccess: () => {
      keys.clear();
      qc.invalidateQueries({ queryKey: inventoryKeys.list(warehouseId) });
      toast.success('재고가 조정되었습니다.');
    },
    onError: (error) => toast.error(getApiError(error, '재고 조정에 실패했습니다.')),
  });
}

export function useCreateInventory(warehouseId: number) {
  const qc = useQueryClient();
  const keys = useIdempotencyKeys();
  return useMutation({
    mutationFn: ({
      itemId,
      quantity,
      safetyStock,
    }: {
      itemId: number;
      quantity: number;
      safetyStock: number;
    }) => inventoryApi.create(warehouseId, itemId, quantity, safetyStock,
      keys.keyFor({ warehouseId, itemId, quantity, safetyStock })),
    onSuccess: () => {
      keys.clear();
      qc.invalidateQueries({ queryKey: inventoryKeys.list(warehouseId) });
      toast.success('재고가 등록되었습니다.');
    },
    onError: (error) => toast.error(getApiError(error, '재고 등록에 실패했습니다.')),
  });
}
