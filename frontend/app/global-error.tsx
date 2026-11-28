'use client';

import { useEffect } from 'react';
import { CrashFallback } from '@/components/common/CrashFallback';
import './globals.css';

interface GlobalErrorProps {
  error: Error & { digest?: string };
  reset: () => void;
}

/** 루트 레이아웃까지 깨졌을 때의 경계. html · body와 전역 스타일 직접 포함 */
export default function GlobalError({ error, reset }: GlobalErrorProps) {
  useEffect(() => {
    console.error('[GlobalError]', error);
  }, [error]);

  return (
    <html lang="ko">
      <body className="antialiased">
        <main className="flex min-h-screen items-center justify-center">
          <CrashFallback onRetry={reset} />
        </main>
      </body>
    </html>
  );
}
