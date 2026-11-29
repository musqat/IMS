'use client';
import { ErrorState } from '@/components/common/ErrorState';
import { useShareHistory } from '@/hooks/queries/useWarehouses';
import { isQueryFailed } from '@/lib/utils/queryState';
import type { ShareAction, WarehouseShareHistoryResponse } from '@/lib/types';

const ACTION_LABEL: Record<ShareAction, string> = {
  GRANT: '부여',
  CHANGE: '변경',
  REVOKE: '회수',
  PARTNERSHIP_ENDED: '파트너 해제로 회수',
};

const PERMISSION_LABEL = { VIEW: '조회', FULL: '전체' } as const;

/** 이력 한 줄. 회수는 잃은 권한 표시 */
export function describeShareHistory(h: WarehouseShareHistoryResponse): string {
  return `${h.targetCompanyName} · ${ACTION_LABEL[h.action]} (${PERMISSION_LABEL[h.permission]})`;
}

/** 공유 권한 변경 이력 (소유자 전용) */
export function ShareHistoryList({ warehouseId }: { warehouseId: number }) {
  const query = useShareHistory(warehouseId);

  if (isQueryFailed(query)) {
    return <ErrorState message="공유 이력을 불러오지 못했습니다." onRetry={() => query.refetch()} />;
  }
  if (query.data === undefined) {
    return <p className="text-xs text-stone-400">불러오는 중…</p>;
  }
  if (query.data.length === 0) {
    return <p className="text-xs text-stone-400">아직 공유한 적이 없습니다.</p>;
  }

  return (
    <ul className="max-h-40 space-y-1.5 overflow-y-auto text-xs">
      {query.data.map((h) => (
        <li key={h.id} className="flex items-baseline justify-between gap-3">
          <span className="text-stone-700">{describeShareHistory(h)}</span>
          <span className="shrink-0 text-stone-400">
            {h.createdAt.slice(0, 16).replace('T', ' ')} · {h.actorCompanyName}
          </span>
        </li>
      ))}
    </ul>
  );
}
