import type { CounterpartyResponse } from '@/lib/types';

export interface SharePartnerOption {
  companyCode: string;
  label: string;
}

/** 공유 대상 선택지. 파트너 목록에서 연결됨 상태인 줄만 */
export function sharePartnerOptions(partners: CounterpartyResponse[]): SharePartnerOption[] {
  return partners.flatMap((p) =>
    p.linked && p.linkedCompanyCode !== null && p.linkedCompanyName !== null
      ? [{ companyCode: p.linkedCompanyCode, label: partnerLabel(p.name, p.linkedCompanyName) }]
      : [],
  );
}

/** 내가 부르는 이름이 회사명과 다르면 둘 다 표시 */
function partnerLabel(name: string, companyName: string): string {
  return name !== companyName ? `${name} (${companyName})` : companyName;
}
