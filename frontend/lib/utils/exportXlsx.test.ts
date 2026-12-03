import { describe, expect, it } from 'vitest';
import { NO_COUNTERPARTY, pivotByDate } from './exportXlsx';
import type { InventoryExportRow } from '@/lib/types';

const row = (over: Partial<InventoryExportRow>): InventoryExportRow => ({
  itemCode: 'F001',
  itemName: '완성품',
  type: 'OUT',
  delta: -10,
  date: '2026-12-01',
  counterpartyName: null,
  ...over,
});

describe('pivotByDate', () => {
  it('품목별 - 같은 품목 · 같은 날은 합치고 날짜는 오름차순', () => {
    const pivot = pivotByDate(
      [
        row({ date: '2026-12-02', delta: -5 }),
        row({ date: '2026-12-01', delta: -10 }),
        row({ date: '2026-12-01', delta: -3 }),
        row({ itemCode: 'F002', itemName: '다른 완성품', date: '2026-12-02', delta: -7 }),
      ],
      'item',
      true,
    );

    expect(pivot.labelHeaders).toEqual(['품목코드', '품목명']);
    expect(pivot.dates).toEqual(['2026-12-01', '2026-12-02']);
    expect(pivot.lines).toEqual([
      { labels: ['F001', '완성품'], values: [13, 5], total: 18 },
      { labels: ['F002', '다른 완성품'], values: [0, 7], total: 7 },
    ]);
    expect(pivot.colTotals).toEqual([13, 12]);
    expect(pivot.grandTotal).toBe(25);
  });

  it('파트너별 - 품목이 달라도 같은 상대로 묶고 상대 없는 행은 미지정', () => {
    const pivot = pivotByDate(
      [
        row({ counterpartyName: '소매 채널', delta: -10 }),
        row({ counterpartyName: '소매 채널', itemCode: 'F002', delta: -4 }),
        row({ counterpartyName: '이스마트코리아(주)', delta: -6 }),
        row({ counterpartyName: null, delta: -1 }),
      ],
      'counterparty',
      true,
    );

    expect(pivot.labelHeaders).toEqual(['파트너']);
    expect(pivot.lines).toEqual([
      { labels: ['소매 채널'], values: [14], total: 14 },
      { labels: ['이스마트코리아(주)'], values: [6], total: 6 },
      { labels: [NO_COUNTERPARTY], values: [1], total: 1 },
    ]);
    expect(pivot.grandTotal).toBe(21);
  });

  it('부호 유지 - 입출고 합산은 입고 양수 · 출고 음수 그대로', () => {
    const pivot = pivotByDate(
      [row({ type: 'IN', delta: 20 }), row({ type: 'OUT', delta: -8 })],
      'item',
      false,
    );

    expect(pivot.lines[0].values).toEqual([12]);
  });
});
