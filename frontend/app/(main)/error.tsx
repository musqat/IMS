'use client';

import { useEffect } from 'react';
import { CrashFallback } from '@/components/common/CrashFallback';

interface MainErrorProps {
  error: Error & { digest?: string };
  reset: () => void;
}

/** 인증 화면의 렌더 예외 경계. 사이드바 · 헤더 유지 */
export default function MainError({ error, reset }: MainErrorProps) {
  useEffect(() => {
    console.error('[AppError]', error);
  }, [error]);

  return <CrashFallback onRetry={reset} />;
}
