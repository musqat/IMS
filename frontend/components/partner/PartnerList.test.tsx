import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ConfirmProvider } from '@/components/common/ConfirmProvider';
import type { CounterpartyResponse } from '@/lib/types';

vi.mock('@/lib/api/counterparty', () => ({
  counterpartyApi: {
    create: vi.fn(async () => ({})),
    rename: vi.fn(async () => ({})),
    remove: vi.fn(async () => {}),
    inviteLink: vi.fn(async () => ({ partnershipId: 100, inviteToken: 'token-1' })),
  },
}));
vi.mock('@/lib/api/partnership', () => ({
  partnershipApi: {
    remove: vi.fn(async () => {}),
    invite: vi.fn(async () => ({ partnershipId: 101, inviteToken: 'token-2' })),
  },
}));

import { counterpartyApi } from '@/lib/api/counterparty';
import { partnershipApi } from '@/lib/api/partnership';
import { PartnerList } from './PartnerList';

const registered: CounterpartyResponse = {
  id: 11, name: '소매 채널', linked: false,
  linkedCompanyName: null, linkedCompanyCode: null, partnershipId: null,
};
const linked: CounterpartyResponse = {
  id: 10, name: '비전전자', linked: true,
  linkedCompanyName: '비전전자(주)', linkedCompanyCode: 'B001', partnershipId: 100,
};

function renderList(partners: CounterpartyResponse[]) {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <ConfirmProvider>
        <PartnerList title="내 파트너사" partners={partners} />
      </ConfirmProvider>
    </QueryClientProvider>
  );
}

describe('PartnerList', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('등록만 줄 - 배지와 연결 초대 · 삭제 동작, 해제 없음', () => {
    renderList([registered]);
    const row = within(screen.getByTestId('partner-11'));

    expect(row.getByText('등록만')).toBeInTheDocument();
    expect(row.getByRole('button', { name: /연결 초대/ })).toBeInTheDocument();
    expect(row.getByRole('button', { name: '파트너 삭제' })).toBeInTheDocument();
    expect(row.queryByRole('button', { name: '파트너십 해제' })).not.toBeInTheDocument();
  });

  it('연결됨 줄 - 배지와 회사 공식 이름, 해제 동작, 삭제 · 연결 초대 없음', () => {
    renderList([linked]);
    const row = within(screen.getByTestId('partner-10'));

    expect(row.getByText('연결됨')).toBeInTheDocument();
    expect(row.getByText('비전전자(주)')).toBeInTheDocument();
    expect(row.getByRole('button', { name: '파트너십 해제' })).toBeInTheDocument();
    expect(row.queryByRole('button', { name: '파트너 삭제' })).not.toBeInTheDocument();
    expect(row.queryByRole('button', { name: /연결 초대/ })).not.toBeInTheDocument();
  });

  it('연결됨 줄 - 이름이 회사 공식 이름과 같으면 한 번만 표시', () => {
    renderList([{ ...linked, name: '비전전자(주)' }]);

    expect(screen.getAllByText('비전전자(주)')).toHaveLength(1);
  });

  it('삭제 - 확인을 거쳐 그 줄 삭제', async () => {
    const user = userEvent.setup();
    renderList([registered]);

    await user.click(screen.getByRole('button', { name: '파트너 삭제' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: '삭제' }));

    await waitFor(() => expect(counterpartyApi.remove).toHaveBeenCalledWith(11));
  });

  it('해제 - 확인을 거쳐 그 줄의 파트너십 해제, 줄 삭제는 호출 없음', async () => {
    const user = userEvent.setup();
    renderList([linked]);

    await user.click(screen.getByRole('button', { name: '파트너십 해제' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: '해제' }));

    await waitFor(() => expect(partnershipApi.remove).toHaveBeenCalledWith(100));
    expect(counterpartyApi.remove).not.toHaveBeenCalled();
  });

  it('이름 수정 - 앞뒤 공백을 뺀 새 이름으로 저장', async () => {
    const user = userEvent.setup();
    renderList([registered]);

    await user.click(screen.getByRole('button', { name: '이름 수정' }));
    const input = await screen.findByLabelText('이름');
    await user.clear(input);
    await user.type(input, ' 온라인몰 ');
    await user.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => expect(counterpartyApi.rename).toHaveBeenCalledWith(11, '온라인몰'));
  });

  it('연결 초대 - 그 줄의 ID와 회사 코드로 초대, 일반 초대는 호출 없음', async () => {
    const user = userEvent.setup();
    renderList([registered]);

    await user.click(screen.getByRole('button', { name: /연결 초대/ }));
    await user.type(await screen.findByLabelText('파트너 회사 코드'), 'B001');
    await user.click(screen.getByRole('button', { name: '초대 생성' }));

    await waitFor(() => expect(counterpartyApi.inviteLink).toHaveBeenCalledWith(11, 'B001'));
    expect(partnershipApi.invite).not.toHaveBeenCalled();
    expect(await screen.findByDisplayValue('token-1')).toBeInTheDocument();
  });
});
