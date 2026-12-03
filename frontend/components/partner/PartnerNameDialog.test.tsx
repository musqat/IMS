import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';

vi.mock('@/lib/api/counterparty', () => ({
  counterpartyApi: {
    create: vi.fn(async () => ({})),
    rename: vi.fn(async () => ({})),
  },
}));

import { counterpartyApi } from '@/lib/api/counterparty';
import { PartnerNameDialog } from './PartnerNameDialog';

function renderDialog(onClose = vi.fn()) {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PartnerNameDialog open onClose={onClose} />
    </QueryClientProvider>
  );
  return onClose;
}

describe('PartnerNameDialog 새 등록', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('이름을 적고 저장 - 공백을 뺀 이름으로 등록하고 창 닫힘', async () => {
    const user = userEvent.setup();
    const onClose = renderDialog();

    await user.type(screen.getByLabelText('이름'), '  소매 채널 ');
    await user.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => expect(counterpartyApi.create).toHaveBeenCalledWith('소매 채널'));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(counterpartyApi.rename).not.toHaveBeenCalled();
  });

  it('공백뿐인 이름 - 저장 비활성', async () => {
    const user = userEvent.setup();
    renderDialog();

    await user.type(screen.getByLabelText('이름'), '   ');

    expect(screen.getByRole('button', { name: '저장' })).toBeDisabled();
  });

  it('등록 실패 - 창을 닫지 않음', async () => {
    vi.mocked(counterpartyApi.create).mockRejectedValueOnce(new Error('409'));
    const user = userEvent.setup();
    const onClose = renderDialog();

    await user.type(screen.getByLabelText('이름'), '소매 채널');
    await user.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => expect(counterpartyApi.create).toHaveBeenCalled());
    expect(onClose).not.toHaveBeenCalled();
  });
});
