import { apiClient, unwrapAs } from './client';
import type { CounterpartyOptionResponse, CounterpartyResponse, InviteResponse } from '../types';

export const counterpartyApi = {
  getList: (): Promise<CounterpartyResponse[]> =>
    apiClient.get('/counterparties').then(unwrapAs<CounterpartyResponse[]>()),

  create: (name: string): Promise<CounterpartyResponse> =>
    apiClient.post('/counterparties', { name }).then(unwrapAs<CounterpartyResponse>()),

  rename: (counterpartyId: number, name: string): Promise<CounterpartyResponse> =>
    apiClient.patch(`/counterparties/${counterpartyId}`, { name }).then(unwrapAs<CounterpartyResponse>()),

  remove: (counterpartyId: number): Promise<void> =>
    apiClient.delete(`/counterparties/${counterpartyId}`).then(() => {}),

  /** 등록만 파트너에게 회사 코드로 연결 초대 */
  inviteLink: (counterpartyId: number, companyCode: string): Promise<InviteResponse> =>
    apiClient.post(`/counterparties/${counterpartyId}/invite`, { companyCode }).then(unwrapAs<InviteResponse>()),

  /** 이 창고의 입출고에 고를 수 있는 입고처 · 출고처. 창고 소유자의 파트너 목록 */
  getOptions: (warehouseId: number): Promise<CounterpartyOptionResponse[]> =>
    apiClient.get(`/warehouses/${warehouseId}/counterparties`).then(unwrapAs<CounterpartyOptionResponse[]>()),
};
