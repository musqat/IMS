import { useQuery } from '@tanstack/react-query';
import { counterpartyApi } from '@/lib/api/counterparty';

export const counterpartyKeys = {
  all: () => ['counterparties'] as const,
  list: () => ['counterparties', 'list'] as const,
  options: (warehouseId: number) => ['counterparties', 'options', warehouseId] as const,
};

/** 내 파트너 목록. 등록만 · 연결됨 줄을 함께 */
export function useCounterparties() {
  return useQuery({ queryKey: counterpartyKeys.list(), queryFn: counterpartyApi.getList });
}

/** 입출고 창의 입고처 · 출고처 선택지 */
export function useCounterpartyOptions(warehouseId: number, enabled = true) {
  return useQuery({
    queryKey: counterpartyKeys.options(warehouseId),
    queryFn: () => counterpartyApi.getOptions(warehouseId),
    enabled,
  });
}
