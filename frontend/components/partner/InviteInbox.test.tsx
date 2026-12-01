import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ConfirmProvider } from '@/components/common/ConfirmProvider';
import type { PartnershipResponse } from '@/lib/types';

vi.mock('@/lib/api/partnership', () => ({
  partnershipApi: {
    acceptById: vi.fn(async () => ({})),
    cancelInvite: vi.fn(async () => {}),
    declineInvite: vi.fn(async () => {}),
  },
}));

import { partnershipApi } from '@/lib/api/partnership';
import { InviteInbox } from './InviteInbox';

const invite: PartnershipResponse = {
  id: 7, mainId: 1, mainCompanyName: '아이테크조립(주)', mainCompanyCode: 'A001',
  subId: 4, subCompanyName: '디로지스(주)', subCompanyCode: 'D001',
  status: 'PENDING', acceptedAt: null, alias: null, inviteExpiresAt: null,
} as PartnershipResponse;

function renderInbox() {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <ConfirmProvider>
        <InviteInbox direction="received" invites={[invite]} />
      </ConfirmProvider>
    </QueryClientProvider>
  );
}

/** 받은 초대 거절 — 확인을 거쳐 거절 API 호출 */
describe('InviteInbox 받은 초대', () => {
  beforeEach(() => {
    vi.mocked(partnershipApi.declineInvite).mockClear();
  });

  it('거절 - 확인 창에서 거절을 누르면 그 초대를 거절', async () => {
    const user = userEvent.setup();
    renderInbox();

    await user.click(screen.getByRole('button', { name: '거절' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: '초대 거절' }));

    await waitFor(() => expect(partnershipApi.declineInvite).toHaveBeenCalledWith(7));
  });

  it('거절 확인 창에서 취소 - 호출 없음', async () => {
    const user = userEvent.setup();
    renderInbox();

    await user.click(screen.getByRole('button', { name: '거절' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: '닫기' }));

    expect(partnershipApi.declineInvite).not.toHaveBeenCalled();
  });
});
