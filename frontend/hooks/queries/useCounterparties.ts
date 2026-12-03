import { useQuery } from '@tanstack/react-query';
import { counterpartyApi } from '@/lib/api/counterparty';

export const counterpartyKeys = {
  list: () => ['counterparties', 'list'] as const,
};

/** 내 파트너 목록. 등록만 · 연결됨 줄을 함께 */
export function useCounterparties() {
  return useQuery({ queryKey: counterpartyKeys.list(), queryFn: counterpartyApi.getList });
}
