import { describe, expect, it } from 'vitest';
import { describeShareHistory } from './ShareHistoryList';
import type { WarehouseShareHistoryResponse } from '@/lib/types';

/**
 * 공유 이력 한 줄 문구. 회수 줄은 잃은 권한 표시
 */
describe('describeShareHistory', () => {
  const history = (over: Partial<WarehouseShareHistoryResponse>): WarehouseShareHistoryResponse => ({
    id: 1,
    targetCompanyName: 'B사',
    targetCompanyCode: '2000000001',
    action: 'GRANT',
    permission: 'VIEW',
    actorCompanyName: 'A사',
    createdAt: '2026-11-25T10:00:00',
    ...over,
  });

  it('부여 - 받은 권한 표시', () => {
    expect(describeShareHistory(history({ action: 'GRANT', permission: 'VIEW' }))).toBe('B사 · 부여 (조회)');
  });

  it('회수 - 잃은 권한 표시', () => {
    expect(describeShareHistory(history({ action: 'REVOKE', permission: 'FULL' }))).toBe('B사 · 회수 (전체)');
  });

  it('파트너 해제 회수 - 소유자 회수와 구분', () => {
    expect(describeShareHistory(history({ action: 'PARTNERSHIP_ENDED', permission: 'FULL' })))
      .toBe('B사 · 파트너 해제로 회수 (전체)');
  });
});
