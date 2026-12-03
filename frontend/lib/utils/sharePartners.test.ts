import { describe, expect, it } from 'vitest';
import { sharePartnerOptions } from './sharePartners';
import type { CounterpartyResponse } from '@/lib/types';

/** 공유 대상 선택지. 계정으로 연결된 파트너만 공유 대상 */
describe('sharePartnerOptions', () => {
  const partner = (over: Partial<CounterpartyResponse>): CounterpartyResponse => ({
    id: 1,
    name: 'B사',
    linked: true,
    linkedCompanyName: 'B사',
    linkedCompanyCode: 'B001',
    partnershipId: 100,
    ...over,
  });

  it('연결됨 줄은 초대 방향과 무관하게 모두 포함', () => {
    const partners = [
      partner({ id: 1, name: 'B사', linkedCompanyName: 'B사', linkedCompanyCode: 'B001' }),
      partner({ id: 2, name: 'E사', linkedCompanyName: 'E사', linkedCompanyCode: 'E001' }),
    ];

    expect(sharePartnerOptions(partners)).toEqual([
      { companyCode: 'B001', label: 'B사' },
      { companyCode: 'E001', label: 'E사' },
    ]);
  });

  it('등록만 줄 제외', () => {
    const partners = [
      partner({ id: 3, name: '소매 채널', linked: false, linkedCompanyName: null, linkedCompanyCode: null, partnershipId: null }),
    ];

    expect(sharePartnerOptions(partners)).toEqual([]);
  });

  it('내가 부르는 이름이 회사명과 다르면 함께 표시', () => {
    const partners = [partner({ name: '이스마트', linkedCompanyName: 'E사', linkedCompanyCode: 'E001' })];

    expect(sharePartnerOptions(partners)).toEqual([{ companyCode: 'E001', label: '이스마트 (E사)' }]);
  });

  it('이름이 회사명과 같으면 회사명만', () => {
    expect(sharePartnerOptions([partner({})])).toEqual([{ companyCode: 'B001', label: 'B사' }]);
  });
});
