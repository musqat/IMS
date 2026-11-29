import type { PartnershipResponse } from '@/lib/types';

export interface SharePartnerOption {
  companyCode: string;
  label: string;
}

/**
 * 공유 대상 파트너 선택지. 초대 방향과 무관하게 수락된 파트너 전부
 *
 * @param subs  내가 초대한 파트너십
 * @param mains 나를 초대한 파트너십
 */
export function sharePartnerOptions(
  subs: PartnershipResponse[],
  mains: PartnershipResponse[],
): SharePartnerOption[] {
  const options = new Map<string, SharePartnerOption>();
  for (const p of subs) {
    if (p.status === 'ACCEPTED') {
      options.set(p.subCompanyCode, { companyCode: p.subCompanyCode, label: partnerLabel(p.alias, p.subCompanyName) });
    }
  }
  for (const p of mains) {
    if (p.status === 'ACCEPTED' && !options.has(p.mainCompanyCode)) {
      options.set(p.mainCompanyCode, { companyCode: p.mainCompanyCode, label: partnerLabel(p.alias, p.mainCompanyName) });
    }
  }
  return [...options.values()];
}

/** 별명이 회사명과 다르면 둘 다 표시 */
function partnerLabel(alias: string | null, companyName: string): string {
  return alias && alias !== companyName ? `${alias} (${companyName})` : companyName;
}
