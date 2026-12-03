import { describe, it, expect, vi } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';

vi.mock('@/lib/api/inventory', () => ({
  inventoryApi: {
    getHistory: vi.fn(async () => ({
      content: [
        { id: 3, type: 'OUT', delta: -10, memo: '납품', createdAt: '2026-12-03T10:00:00', counterpartyId: 11, counterpartyName: '소매 채널' },
        { id: 2, type: 'IN', delta: 30, memo: null, createdAt: '2026-12-02T10:00:00', counterpartyId: 10, counterpartyName: '비전전자' },
        { id: 1, type: 'ADJUSTMENT', delta: -2, memo: '실사', createdAt: '2026-12-01T10:00:00', counterpartyId: null, counterpartyName: null },
      ],
    })),
  },
}));

import { HistoryDrawer } from './HistoryDrawer';

function renderDrawer(linkCounterparty: boolean) {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <HistoryDrawer open onClose={vi.fn()} warehouseId={5} itemId={20} itemName="완성품" linkCounterparty={linkCounterparty} />
    </QueryClientProvider>
  );
}

describe('HistoryDrawer 입고처 · 출고처', () => {
  it('출고는 출고처, 입고는 입고처로 표시하고 상대 없는 이력은 표시 없음', async () => {
    renderDrawer(false);

    expect(within(await screen.findByTestId('history-3')).getByText(/출고처/)).toHaveTextContent('출고처 소매 채널');
    expect(within(screen.getByTestId('history-2')).getByText(/입고처/)).toHaveTextContent('입고처 비전전자');
    expect(within(screen.getByTestId('history-1')).queryByText(/입고처|출고처/)).not.toBeInTheDocument();
  });

  it('창고 소유자 화면 - 상대 이름이 파트너 목록 링크', async () => {
    renderDrawer(true);

    const link = await screen.findByRole('link', { name: '소매 채널' });
    expect(link).toHaveAttribute('href', '/partners');
  });

  it('공유받은 화면 - 상대 이름은 글자만', async () => {
    renderDrawer(false);

    await screen.findByTestId('history-3');
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
  });
});
