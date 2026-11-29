'use client';
import { Button } from '@/components/ui/button';
import { ErrorState } from '@/components/common/ErrorState';
import { useConfirm } from '@/components/common/ConfirmProvider';
import { useRevokeShare } from '@/hooks/mutations/useWarehouseMutations';
import { useWarehouseShares } from '@/hooks/queries/useWarehouses';
import { isQueryFailed } from '@/lib/utils/queryState';

const PERMISSION_LABEL = { VIEW: '조회', FULL: '전체' } as const;

/** 창고의 현재 공유 목록과 회수 (소유자 전용) */
export function CurrentShareList({ warehouseId }: { warehouseId: number }) {
  const query = useWarehouseShares(warehouseId);
  const { mutate: revoke, isPending } = useRevokeShare();
  const confirm = useConfirm();

  if (isQueryFailed(query)) {
    return <ErrorState message="공유 목록을 불러오지 못했습니다." onRetry={() => query.refetch()} />;
  }
  if (query.data === undefined) {
    return <p className="text-xs text-stone-400">불러오는 중…</p>;
  }
  if (query.data.length === 0) {
    return <p className="text-xs text-stone-400">공유 중인 파트너가 없습니다.</p>;
  }

  return (
    <ul className="space-y-1.5 text-sm">
      {query.data.map((s) => (
        <li key={s.id} className="flex items-center justify-between gap-3">
          <span className="text-stone-700">
            {s.sharedWithCompanyName}
            <span className="ml-1.5 text-xs text-stone-400">{PERMISSION_LABEL[s.permission]}</span>
          </span>
          <Button
            type="button"
            size="sm"
            variant="outline"
            disabled={isPending}
            onClick={async () => {
              const ok = await confirm({
                title: `${s.sharedWithCompanyName}의 공유를 회수하시겠습니까?`,
                description: '이 창고의 재고 조회와 입출고가 바로 막힙니다.',
                confirmLabel: '회수',
                destructive: true,
              });
              if (ok) revoke({ warehouseId, companyCode: s.sharedWithCompanyCode });
            }}
          >
            회수
          </Button>
        </li>
      ))}
    </ul>
  );
}
