import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';

vi.mock('@/lib/api/warehouse', () => ({
  warehouseApi: {
    getList: vi.fn(async () => [
      { id: 5, name: '서울 조립창고', location: '서울', ownerId: 1, ownerCompanyName: '아이테크조립(주)', active: true },
    ]),
    getShared: vi.fn(async () => []),
  },
}));
vi.mock('@/lib/api/inventory', () => ({
  inventoryApi: {
    getCounterpartySummary: vi.fn(),
  },
}));

import { inventoryApi } from '@/lib/api/inventory';
import { CounterpartySummarySection } from './CounterpartySummarySection';

function renderSection() {
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <CounterpartySummarySection startDate="2026-11-01" endDate="2026-11-30" />
    </QueryClientProvider>
  );
}

async function selectWarehouse() {
  const user = userEvent.setup();
  const select = screen.getByLabelText('파트너별 입출고 창고');
  await waitFor(() => expect(within(select).getByRole('option', { name: '서울 조립창고' })).toBeInTheDocument());
  await user.selectOptions(select, '5');
}

describe('CounterpartySummarySection', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('창고를 고르기 전 - 안내만, 집계 조회 없음', () => {
    renderSection();

    expect(screen.getByText('창고를 선택하세요.')).toBeInTheDocument();
    expect(inventoryApi.getCounterpartySummary).not.toHaveBeenCalled();
  });

  it('창고 선택 - 그 창고와 기간으로 조회하고 파트너별 입고 · 출고 · 건수 표시', async () => {
    vi.mocked(inventoryApi.getCounterpartySummary).mockResolvedValue([
      { counterpartyId: 3, counterpartyName: '이스마트코리아(주)', inbound: 0, outbound: 1200, count: 5 },
      { counterpartyId: 1, counterpartyName: '비전전자', inbound: 300, outbound: 0, count: 4 },
    ]);
    renderSection();
    await selectWarehouse();

    const customer = within(await screen.findByTestId('summary-3'));
    expect(inventoryApi.getCounterpartySummary).toHaveBeenCalledWith(5, '2026-11-01', '2026-11-30');
    expect(customer.getByText('이스마트코리아(주)')).toBeInTheDocument();
    expect(customer.getByText('1,200')).toBeInTheDocument();
    expect(customer.getByText('5')).toBeInTheDocument();
    expect(within(screen.getByTestId('summary-1')).getByText('300')).toBeInTheDocument();
  });

  it('상대 없이 기록한 입출고 - 미지정 줄', async () => {
    vi.mocked(inventoryApi.getCounterpartySummary).mockResolvedValue([
      { counterpartyId: null, counterpartyName: null, inbound: 10, outbound: 4, count: 2 },
    ]);
    renderSection();
    await selectWarehouse();

    expect(within(await screen.findByTestId('summary-none')).getByText('미지정')).toBeInTheDocument();
  });

  it('기간 안에 입출고 없음 - 빈 안내', async () => {
    vi.mocked(inventoryApi.getCounterpartySummary).mockResolvedValue([]);
    renderSection();
    await selectWarehouse();

    expect(await screen.findByText('기간 안에 입고 · 출고가 없습니다.')).toBeInTheDocument();
  });
});
