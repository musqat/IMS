import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';

vi.mock('./wake', () => ({ waitForServer: vi.fn(async () => {}) }));

import { apiClient } from './client';
import { waitForServer } from './wake';

function errorWith(status: number, config: InternalAxiosRequestConfig) {
  const err = new AxiosError(`status ${status}`);
  err.config = config;
  err.response = { status, data: {}, statusText: '', headers: {}, config };
  return err;
}

/**
 * 기동 중 503 — Render가 서버를 깨우는 동안 돌려주는 응답. 깨어날 때까지 기다렸다가 한 번만 재시도
 */
describe('응답 인터셉터 기동 대기', () => {
  const originalAdapter = apiClient.defaults.adapter;
  let calls = 0;

  beforeEach(() => {
    calls = 0;
    vi.mocked(waitForServer).mockClear();
  });

  afterEach(() => {
    apiClient.defaults.adapter = originalAdapter;
  });

  it('503 다음 정상 - 서버를 기다린 뒤 재시도해 성공', async () => {
    apiClient.defaults.adapter = async (config) => {
      calls += 1;
      if (calls === 1) throw errorWith(503, config);
      return { data: { data: 'ok' }, status: 200, statusText: '', headers: {}, config };
    };

    const res = await apiClient.post('/users/login', { email: 'a', password: 'b' });

    expect(res.data.data).toBe('ok');
    expect(waitForServer).toHaveBeenCalledTimes(1);
    expect(calls).toBe(2);
  });

  it('재시도도 503 - 한 번만 재시도하고 실패', async () => {
    apiClient.defaults.adapter = async (config) => {
      calls += 1;
      throw errorWith(503, config);
    };

    await expect(apiClient.get('/warehouses')).rejects.toBeTruthy();

    expect(calls).toBe(2);
  });

  it('503이 아닌 실패 - 기다리지 않음', async () => {
    apiClient.defaults.adapter = async (config) => {
      calls += 1;
      throw errorWith(500, config);
    };

    await expect(apiClient.get('/warehouses')).rejects.toBeTruthy();

    expect(waitForServer).not.toHaveBeenCalled();
    expect(calls).toBe(1);
  });
});
