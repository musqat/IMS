import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { InventoryResponse } from '@/lib/types';

vi.mock('@/lib/api/inventory', () => ({
  inventoryApi: {
    stockIn: vi.fn(async () => ({})),
    stockOut: vi.fn(async () => ({})),
    adjust: vi.fn(async () => ({})),
  },
}));
vi.mock('@/lib/api/counterparty', () => ({
  counterpartyApi: {
    getOptions: vi.fn(async () => [
      { id: 10, name: '비전전자' },
      { id: 11, name: '소매 채널' },
    ]),
  },
}));

import { inventoryApi } from '@/lib/api/inventory';
import { counterpartyApi } from '@/lib/api/counterparty';
import { InventoryActionDialog, type ActionMode } from './InventoryActionDialog';

const inventory = {
  id: 1, warehouseId: 5, itemId: 20, itemCode: 'F001', itemName: '완성품',
  type: 'PRODUCT', quantity: 100, safetyStock: 10, warning: null,
} as unknown as InventoryResponse;

function renderDialog(mode: ActionMode) {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <InventoryActionDialog open onClose={vi.fn()} mode={mode} warehouseId={5} inventory={inventory} />
    </QueryClientProvider>
  );
}

/** 선택지를 받은 뒤라야 목록에 있는 이름인지 가릴 수 있음 */
async function optionsLoaded() {
  await waitFor(() => expect(document.querySelectorAll('#counterparty-options option')).toHaveLength(2));
}

describe('InventoryActionDialog 입고처 · 출고처', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('출고 - 목록에 있는 이름이면 그 줄의 id로 기록', async () => {
    const user = userEvent.setup();
    renderDialog('OUT');
    await optionsLoaded();

    await user.type(screen.getByLabelText('출고 수량'), '10');
    await user.type(screen.getByLabelText('출고처 (선택)'), '소매 채널');
    await user.click(screen.getByRole('button', { name: '출고' }));

    await waitFor(() => expect(inventoryApi.stockOut).toHaveBeenCalled());
    expect(vi.mocked(inventoryApi.stockOut).mock.calls[0][5]).toEqual({ id: 11 });
    expect(screen.queryByText(/목록에 없는 이름입니다/)).not.toBeInTheDocument();
  });

  it('출고 - 목록에 없는 이름이면 안내를 띄우고 새 이름으로 기록', async () => {
    const user = userEvent.setup();
    renderDialog('OUT');
    await optionsLoaded();

    await user.type(screen.getByLabelText('출고 수량'), '10');
    await user.type(screen.getByLabelText('출고처 (선택)'), '온라인몰');
    expect(screen.getByText(/목록에 없는 이름입니다/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '출고' }));

    await waitFor(() => expect(inventoryApi.stockOut).toHaveBeenCalled());
    expect(vi.mocked(inventoryApi.stockOut).mock.calls[0][5]).toEqual({ name: '온라인몰' });
  });

  it('입고 - 입고처 칸, 비워 두면 상대 없이 기록', async () => {
    const user = userEvent.setup();
    renderDialog('IN');
    await optionsLoaded();

    expect(screen.getByLabelText('입고처 (선택)')).toBeInTheDocument();
    await user.type(screen.getByLabelText('입고 수량'), '30');
    await user.click(screen.getByRole('button', { name: '입고' }));

    await waitFor(() => expect(inventoryApi.stockIn).toHaveBeenCalled());
    expect(vi.mocked(inventoryApi.stockIn).mock.calls[0][5]).toBeUndefined();
  });

  it('재고 조정 - 상대 칸 없음, 선택지도 받지 않음', async () => {
    const user = userEvent.setup();
    renderDialog('ADJUST');

    expect(screen.queryByLabelText(/입고처|출고처/)).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '조정' }));

    await waitFor(() => expect(inventoryApi.adjust).toHaveBeenCalled());
    expect(counterpartyApi.getOptions).not.toHaveBeenCalled();
  });
});
