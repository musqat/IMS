import { describe, expect, it } from 'vitest';
import { sharePartnerOptions } from './sharePartners';
import type { PartnershipResponse } from '@/lib/types';

/** 공유 대상 선택지. 내가 초대한 쪽만 보이던 결함 확인 */
describe('sharePartnerOptions', () => {
  const partnership = (over: Partial<PartnershipResponse>): PartnershipResponse => ({
    id: 1,
    mainId: 1,
    mainCompanyName: 'A사',
    mainCompanyCode: 'A001',
    subId: 2,
    subCompanyName: 'B사',
    subCompanyCode: 'B001',
    status: 'ACCEPTED',
    acceptedAt: null,
    alias: null,
    inviteExpiresAt: null,
    ...over,
  });

  it('내가 초대한 파트너와 나를 초대한 파트너 모두 포함', () => {
    const subs = [partnership({ subCompanyCode: 'B001', subCompanyName: 'B사' })];
    const mains = [partnership({ mainCompanyCode: 'E001', mainCompanyName: 'E사' })];

    expect(sharePartnerOptions(subs, mains)).toEqual([
      { companyCode: 'B001', label: 'B사' },
      { companyCode: 'E001', label: 'E사' },
    ]);
  });

  it('수락 전 초대 제외', () => {
    const subs = [partnership({ status: 'PENDING' })];

    expect(sharePartnerOptions(subs, [])).toEqual([]);
  });

  it('별명이 있으면 별명과 회사명 함께 표시', () => {
    const mains = [partnership({ mainCompanyCode: 'E001', mainCompanyName: 'E사', alias: '이스마트' })];

    expect(sharePartnerOptions([], mains)).toEqual([{ companyCode: 'E001', label: '이스마트 (E사)' }]);
  });

  it('별명이 회사명과 같으면 회사명만', () => {
    const subs = [partnership({ subCompanyCode: 'B001', subCompanyName: 'B사', alias: 'B사' })];

    expect(sharePartnerOptions(subs, [])).toEqual([{ companyCode: 'B001', label: 'B사' }]);
  });

  it('같은 회사가 양쪽에 있으면 한 번만', () => {
    const subs = [partnership({ subCompanyCode: 'B001' })];
    const mains = [partnership({ mainCompanyCode: 'B001', mainCompanyName: 'B사' })];

    expect(sharePartnerOptions(subs, mains)).toHaveLength(1);
  });
});
