'use client';
import { useState } from 'react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorState } from '@/components/common/ErrorState';
import { isQueryFailed } from '@/lib/utils/queryState';
import { useAccessibleWarehouses, warehouseLabel } from '@/hooks/queries/useWarehouses';
import { useCounterpartySummary } from '@/hooks/queries/useInventories';
import { ArrowLeftRight } from 'lucide-react';
import type { CounterpartySummaryRow } from '@/lib/types';

const SELECT_CN =
  'h-9 rounded-lg border border-input bg-transparent px-2.5 py-1 text-sm ' +
  'outline-none transition-colors focus:border-ring focus:ring-3 focus:ring-ring/50';

/** 상대 없이 기록한 입출고를 묶은 줄의 이름 */
const NO_COUNTERPARTY = '미지정';

interface Props {
  startDate: string;
  endDate: string;
}

/** 가장 큰 값 대비 길이의 막대와 수량. 0이면 막대 없이 흐린 0 */
function Amount({ value, max, barClass }: { value: number; max: number; barClass: string }) {
  if (value === 0) return <span className="text-sm text-stone-300 tabular-nums">0</span>;
  return (
    <div className="flex items-center justify-end gap-2">
      <div className="h-2 w-24 rounded-full bg-stone-100 overflow-hidden">
        <div className={`h-full rounded-full ${barClass}`} style={{ width: `${Math.max(4, (value / max) * 100)}%` }} />
      </div>
      <span className="w-16 text-right text-sm text-stone-700 tabular-nums">{value.toLocaleString()}</span>
    </div>
  );
}

function SummaryRow({ row, max }: { row: CounterpartySummaryRow; max: number }) {
  const unnamed = row.counterpartyId === null;
  return (
    <tr className="border-b border-stone-100 last:border-0" data-testid={`summary-${row.counterpartyId ?? 'none'}`}>
      <td className="py-2.5 pr-3">
        <span className={unnamed ? 'text-sm text-stone-400' : 'text-sm text-stone-800'}>
          {row.counterpartyName ?? NO_COUNTERPARTY}
        </span>
      </td>
      <td className="py-2.5 px-3 text-right"><Amount value={row.inbound} max={max} barClass="bg-emerald-400" /></td>
      <td className="py-2.5 px-3 text-right"><Amount value={row.outbound} max={max} barClass="bg-rose-400" /></td>
      <td className="py-2.5 pl-3 text-right text-sm text-stone-500 tabular-nums">{row.count.toLocaleString()}</td>
    </tr>
  );
}

/**
 * 파트너별 입출고
 * - 기간 안의 입고 · 출고를 상대 파트너별로 합친 표
 * - 출고가 많은 순(백엔드 정렬), 상대 없이 기록한 입출고는 맨 아래 미지정
 */
export function CounterpartySummarySection({ startDate, endDate }: Props) {
  const [warehouseId, setWarehouseId] = useState<number | null>(null);

  const { data: warehouses, isFailed: warehousesFailed } = useAccessibleWarehouses();
  const summaryQuery = useCounterpartySummary(warehouseId ?? 0, startDate, endDate);

  const rows = summaryQuery.data ?? [];
  const failed = isQueryFailed(summaryQuery) || warehousesFailed;
  const max = Math.max(1, ...rows.map((r) => Math.max(r.inbound, r.outbound)));

  return (
    <Card>
      <CardHeader className="flex flex-row items-center justify-between gap-3 flex-wrap">
        <div className="flex items-center gap-2">
          <ArrowLeftRight className="h-4 w-4 text-violet-500" />
          <CardTitle className="text-base">파트너별 입출고</CardTitle>
        </div>
        <select
          aria-label="파트너별 입출고 창고"
          className={SELECT_CN}
          value={warehouseId?.toString() ?? ''}
          onChange={(e) => setWarehouseId(e.target.value ? Number(e.target.value) : null)}
        >
          <option value="" disabled>창고 선택</option>
          {warehouses.map((w) => (
            <option key={w.id} value={w.id.toString()}>{warehouseLabel(w)}</option>
          ))}
        </select>
      </CardHeader>

      <CardContent>
        {failed ? (
          <ErrorState message="파트너별 입출고를 불러오지 못했습니다." onRetry={summaryQuery.refetch} />
        ) : !warehouseId ? (
          <p className="text-sm text-stone-400 py-6 text-center">창고를 선택하세요.</p>
        ) : summaryQuery.isLoading ? (
          <div className="space-y-2 py-1">
            {Array.from({ length: 4 }).map((_, i) => (
              <Skeleton key={i} className="h-9 w-full" />
            ))}
          </div>
        ) : rows.length === 0 ? (
          <p className="text-sm text-stone-400 py-6 text-center">기간 안에 입고 · 출고가 없습니다.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[480px]">
              <thead>
                <tr className="border-b border-stone-200">
                  <th className="pb-2 pr-3 text-left text-xs font-semibold text-stone-500">파트너</th>
                  <th className="pb-2 px-3 text-right text-xs font-semibold text-stone-500">입고</th>
                  <th className="pb-2 px-3 text-right text-xs font-semibold text-stone-500">출고</th>
                  <th className="pb-2 pl-3 text-right text-xs font-semibold text-stone-500">건수</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <SummaryRow key={row.counterpartyId ?? 'none'} row={row} max={max} />
                ))}
              </tbody>
            </table>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
