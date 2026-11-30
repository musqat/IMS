import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';
import { waitForServer, subscribeWaking, WAKE_TIMEOUT_MS, type WakeState } from './wake';

/**
 * 기동 대기 — 무료 서버가 잠들어 있으면 첫 요청이 1~3분 기다림
 * 빨리 응답하면 안내 없이 통과, 늦으면 깨우는 중 상태를 알리고 응답할 때까지 재확인
 */
describe('waitForServer', () => {
  const states: WakeState[] = [];
  let unsubscribe: () => void;

  beforeEach(() => {
    vi.useFakeTimers();
    states.length = 0;
    unsubscribe = subscribeWaking((state) => states.push(state));
  });

  afterEach(() => {
    unsubscribe();
    vi.unstubAllGlobals();
    vi.useRealTimers();
  });

  function stubHealth(results: Array<'ok' | 'down'>) {
    const fetchMock = vi.fn(async () => {
      const next = results.length > 1 ? results.shift() : results[0];
      if (next === 'ok') return new Response('{}', { status: 200 });
      return new Response('', { status: 503 });
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
  }

  it('바로 응답 - 깨우는 중 상태 없이 통과', async () => {
    stubHealth(['ok']);

    await waitForServer();

    expect(states).not.toContain('waking');
    expect(states[states.length - 1]).toBe('ready');
  });

  it('처음엔 503, 나중에 응답 - 깨우는 중을 알리고 응답하면 해제', async () => {
    const fetchMock = stubHealth(['down', 'down', 'ok']);

    const done = waitForServer();
    await vi.advanceTimersByTimeAsync(20_000);
    await done;

    expect(states).toContain('waking');
    expect(states[states.length - 1]).toBe('ready');
    expect(fetchMock).toHaveBeenCalledTimes(3);
  });

  it('상한까지 응답 없음 - 실패로 끝나고 상태 해제', async () => {
    stubHealth(['down']);

    const done = waitForServer();
    const assertion = expect(done).rejects.toThrow();
    await vi.advanceTimersByTimeAsync(WAKE_TIMEOUT_MS + 10_000);
    await assertion;

    expect(states[states.length - 1]).toBe('failed');
  });

  it('동시에 여러 곳에서 불러도 확인은 한 번', async () => {
    const fetchMock = stubHealth(['ok']);

    await Promise.all([waitForServer(), waitForServer(), waitForServer()]);

    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});
