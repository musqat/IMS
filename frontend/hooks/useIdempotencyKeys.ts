import { useRef } from 'react';
import { createIdempotencyKeys, type IdempotencyKeys } from '@/lib/api/idempotency';

/** 컴포넌트가 살아 있는 동안 유지되는 요청 키 보관 */
export function useIdempotencyKeys(): IdempotencyKeys {
  const ref = useRef<IdempotencyKeys | null>(null);
  if (ref.current === null) {
    ref.current = createIdempotencyKeys();
  }
  return ref.current;
}
