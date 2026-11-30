import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';
import axios, { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from './client';

function errorWith(status: number | null, config?: InternalAxiosRequestConfig) {
  const err = new AxiosError(status ? `status ${status}` : 'Network Error');
  err.config = config;
  if (status) {
    err.response = { status, data: {}, statusText: '', headers: {}, config: config ?? { headers: new AxiosHeaders() } };
  }
  return err;
}

/**
 * 재발급 실패 처리 — 401만 로그아웃, 서버 일시 오류는 세션 유지
 * 배포 전환 · 콜드 스타트 중 503 한 번에 세션이 지워지던 경로
 */
describe('응답 인터셉터 재발급', () => {
  const originalAdapter = apiClient.defaults.adapter;

  beforeEach(() => {
    localStorage.setItem('accessToken', 'old-access');
    localStorage.setItem('refreshToken', 'refresh');
    apiClient.defaults.adapter = async (config) => {
      throw errorWith(401, config);
    };
  });

  afterEach(() => {
    apiClient.defaults.adapter = originalAdapter;
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('재발급이 401 - 토큰 삭제', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(errorWith(401));

    await expect(apiClient.get('/users/me')).rejects.toBeTruthy();

    expect(localStorage.getItem('accessToken')).toBeNull();
    expect(localStorage.getItem('refreshToken')).toBeNull();
  });

  it.each([503, 500])('재발급이 %d - 토큰 유지, 원래 요청만 실패', async (status) => {
    vi.spyOn(axios, 'post').mockRejectedValue(errorWith(status));

    await expect(apiClient.get('/users/me')).rejects.toBeTruthy();

    expect(localStorage.getItem('accessToken')).toBe('old-access');
    expect(localStorage.getItem('refreshToken')).toBe('refresh');
  });

  it('재발급 중 네트워크 단절 - 토큰 유지', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(errorWith(null));

    await expect(apiClient.get('/users/me')).rejects.toBeTruthy();

    expect(localStorage.getItem('refreshToken')).toBe('refresh');
  });

  it('재발급 성공 - 새 토큰 저장 후 원래 요청 재시도', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { data: { accessToken: 'new-access', refreshToken: 'new-refresh' } } });
    let calls = 0;
    apiClient.defaults.adapter = async (config) => {
      calls += 1;
      if (calls === 1) throw errorWith(401, config);
      return { data: { data: 'ok' }, status: 200, statusText: '', headers: {}, config };
    };

    const res = await apiClient.get('/users/me');

    expect(res.data.data).toBe('ok');
    expect(localStorage.getItem('accessToken')).toBe('new-access');
    expect(localStorage.getItem('refreshToken')).toBe('new-refresh');
  });
});
