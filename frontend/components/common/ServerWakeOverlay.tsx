'use client';
import { useEffect, useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import { useQueryClient } from '@tanstack/react-query';
import { Loader2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { subscribeWaking, waitForServer } from '@/lib/api/wake';

type OverlayState = 'idle' | 'waking' | 'failed';

/**
 * 무료 서버 기동 안내 — 깨우는 동안 화면 전체를 덮고, 준비되면 다음 화면으로
 * 첫 화면에서 기다렸으면 로그인(로그인 상태면 대시보드)으로, 다른 화면이면 그 자리에서 데이터 재조회
 */
export function ServerWakeOverlay() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [state, setState] = useState<OverlayState>('idle');
  const [elapsed, setElapsed] = useState(0);
  const waited = useRef(false);

  useEffect(() => {
    const unsubscribe = subscribeWaking((next) => {
      if (next === 'waking') {
        waited.current = true;
        setState('waking');
        return;
      }
      if (next === 'failed') {
        setState('failed');
        return;
      }
      setState('idle');
      if (!waited.current) return;
      waited.current = false;
      if (window.location.pathname === '/') {
        router.replace(localStorage.getItem('refreshToken') ? '/dashboard' : '/login');
      } else {
        queryClient.invalidateQueries();
      }
    });
    waitForServer().catch(() => {});
    return unsubscribe;
  }, [router, queryClient]);

  useEffect(() => {
    if (state !== 'waking') {
      setElapsed(0);
      return;
    }
    const timer = setInterval(() => setElapsed((s) => s + 1), 1000);
    return () => clearInterval(timer);
  }, [state]);

  if (state === 'failed') {
    return (
      <div role="alertdialog" aria-modal="true" className="fixed inset-0 z-[100] flex items-center justify-center bg-stone-50/95 px-4 backdrop-blur-sm">
        <div className="w-full max-w-sm rounded-xl border border-stone-200 bg-white p-6 text-center shadow-sm">
          <p className="font-medium text-stone-900">서버가 응답하지 않습니다</p>
          <p className="mt-1 break-keep text-sm text-stone-500">잠시 후 다시 시도해 주세요.</p>
          <Button className="mt-4 w-full" onClick={() => window.location.reload()}>
            새로고침
          </Button>
        </div>
      </div>
    );
  }
  if (state !== 'waking') return null;

  return (
    <div role="status" aria-live="polite" className="fixed inset-0 z-[100] flex items-center justify-center bg-stone-50/95 px-4 backdrop-blur-sm">
      <div className="w-full max-w-sm rounded-xl border border-stone-200 bg-white p-6 text-center shadow-sm">
        <Loader2 className="mx-auto h-8 w-8 animate-spin text-violet-600" aria-hidden />
        <p className="mt-3 font-medium text-stone-900">서버를 깨우는 중입니다</p>
        <p className="mt-1 break-keep text-sm text-stone-500">준비되면 바로 넘어갑니다</p>
        <p className="mt-3 text-xs tabular-nums text-stone-400">{elapsed}초</p>
      </div>
    </div>
  );
}
