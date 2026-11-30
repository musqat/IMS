import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, act } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { WakeState } from '@/lib/api/wake';

let listener: ((state: WakeState) => void) | null = null;
const replace = vi.fn();

vi.mock('next/navigation', () => ({ useRouter: () => ({ replace }) }));
vi.mock('@/lib/api/wake', () => ({
  subscribeWaking: (l: (state: WakeState) => void) => {
    listener = l;
    return () => {
      listener = null;
    };
  },
  waitForServer: () => new Promise<void>(() => {}),
}));

import { ServerWakeOverlay } from './ServerWakeOverlay';

/** 무료 서버 기동 안내 — 깨우는 동안 화면 전체를 덮고, 준비되면 다음 화면으로 */
describe('ServerWakeOverlay', () => {
  let queryClient: QueryClient;

  function renderOverlay() {
    return render(
      <QueryClientProvider client={queryClient}>
        <ServerWakeOverlay />
      </QueryClientProvider>
    );
  }

  beforeEach(() => {
    listener = null;
    replace.mockClear();
    queryClient = new QueryClient();
    window.history.pushState({}, '', '/');
  });

  afterEach(() => {
    localStorage.clear();
  });

  it('평소 - 아무것도 안 덮고 이동도 없음', () => {
    renderOverlay();

    act(() => listener?.('ready'));

    expect(screen.queryByRole('status')).toBeNull();
    expect(replace).not.toHaveBeenCalled();
  });

  it('깨우는 중 - 화면을 덮고 경과 시간 표시, 진행 막대는 없음', () => {
    renderOverlay();

    act(() => listener?.('waking'));

    const overlay = screen.getByRole('status');
    expect(overlay.textContent).toContain('서버를 깨우는 중');
    expect(overlay.className).toContain('inset-0');
    expect(screen.queryByRole('progressbar')).toBeNull();
  });

  it('첫 화면에서 기다렸다가 준비됨 - 로그인 화면으로', () => {
    renderOverlay();

    act(() => listener?.('waking'));
    act(() => listener?.('ready'));

    expect(screen.queryByRole('status')).toBeNull();
    expect(replace).toHaveBeenCalledWith('/login');
  });

  it('로그인한 채 첫 화면에서 기다렸다가 준비됨 - 대시보드로', () => {
    localStorage.setItem('refreshToken', 'token');
    renderOverlay();

    act(() => listener?.('waking'));
    act(() => listener?.('ready'));

    expect(replace).toHaveBeenCalledWith('/dashboard');
  });

  it('다른 화면에서 기다렸다가 준비됨 - 그 자리에서 데이터만 다시 조회', () => {
    window.history.pushState({}, '', '/warehouses');
    const invalidate = vi.spyOn(queryClient, 'invalidateQueries');
    renderOverlay();

    act(() => listener?.('waking'));
    act(() => listener?.('ready'));

    expect(replace).not.toHaveBeenCalled();
    expect(invalidate).toHaveBeenCalled();
  });

  it('끝내 응답 없음 - 새로고침 버튼', () => {
    renderOverlay();

    act(() => listener?.('waking'));
    act(() => listener?.('failed'));

    expect(screen.getByRole('alertdialog').textContent).toContain('서버가 응답하지 않습니다');
    expect(screen.getByRole('button', { name: '새로고침' })).toBeTruthy();
  });
});
