/**
 * 서버 기동 대기 — 무료 서버가 잠들어 있으면 첫 요청이 기동(1~3분)을 기다림
 * 빨리 응답하면 아무 표시 없이 통과, 늦으면 깨우는 중 상태를 알리고 응답할 때까지 재확인
 */
const BASE_URL = process.env.NEXT_PUBLIC_API_URL ?? 'http://localhost:8080/api/v1';

/** 기동 대기 상한. 측정한 기동 시간 65~192초 */
export const WAKE_TIMEOUT_MS = 200_000;
/** 이 시간 안에 응답이 없으면 깨우는 중으로 표시. 깨어 있어도 무료 CPU에서 2초쯤 걸릴 때가 있어 그보다 길게 */
const SLOW_MS = 3_000;
const PROBE_TIMEOUT_MS = 10_000;
const RETRY_INTERVAL_MS = 5_000;

/** waking: 응답이 늦어 기다리는 중 · ready: 응답함 · failed: 상한까지 응답 없음 */
export type WakeState = 'waking' | 'ready' | 'failed';
type Listener = (state: WakeState) => void;
const listeners = new Set<Listener>();
let pending: Promise<void> | null = null;

/** 기동 상태 구독. 반환값으로 해제 */
export function subscribeWaking(listener: Listener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

function notify(state: WakeState) {
  listeners.forEach((listener) => listener(state));
}

const sleep = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

/** /health 한 번. 시간 초과 · 연결 실패 · 5xx는 아직 안 깨어남 */
async function probe(): Promise<boolean> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), PROBE_TIMEOUT_MS);
  try {
    const res = await fetch(`${BASE_URL}/health`, { signal: controller.signal, cache: 'no-store' });
    return res.ok;
  } catch {
    return false;
  } finally {
    clearTimeout(timer);
  }
}

/** 서버가 응답할 때까지 대기. 여러 곳에서 동시에 불러도 확인은 하나로 묶음 */
export function waitForServer(): Promise<void> {
  if (pending) return pending;
  pending = (async () => {
    const start = Date.now();
    const slow = setTimeout(() => notify('waking'), SLOW_MS);
    try {
      for (;;) {
        if (await probe()) {
          clearTimeout(slow);
          notify('ready');
          return;
        }
        notify('waking');
        if (Date.now() - start >= WAKE_TIMEOUT_MS) {
          clearTimeout(slow);
          notify('failed');
          throw new Error('서버가 응답하지 않습니다');
        }
        await sleep(RETRY_INTERVAL_MS);
      }
    } finally {
      clearTimeout(slow);
    }
  })().finally(() => {
    pending = null;
  });
  return pending;
}
