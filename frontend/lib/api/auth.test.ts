import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import type { InternalAxiosRequestConfig } from 'axios';
import { apiClient } from './client';
import { authApi } from './auth';

/**
 * 로그아웃 헤더 — 서버가 리프레시 토큰의 세션 ID로 그 기기 세션을 지움
 * 액세스 토큰이 실리면 세션 ID가 없어 서버 세션이 남는 경로
 */
describe('authApi.logout', () => {
  const originalAdapter = apiClient.defaults.adapter;
  let sent: InternalAxiosRequestConfig | undefined;

  beforeEach(() => {
    localStorage.setItem('accessToken', 'access');
    localStorage.setItem('refreshToken', 'refresh');
    apiClient.defaults.adapter = async (config) => {
      sent = config;
      return { data: { data: null }, status: 200, statusText: '', headers: {}, config };
    };
  });

  afterEach(() => {
    apiClient.defaults.adapter = originalAdapter;
    sent = undefined;
    localStorage.clear();
  });

  it('리프레시 토큰을 실어 보냄', async () => {
    await authApi.logout();

    expect(sent?.headers.Authorization).toBe('Bearer refresh');
  });

  it('다른 요청은 액세스 토큰', async () => {
    await authApi.getMe();

    expect(sent?.headers.Authorization).toBe('Bearer access');
  });
});

/**
 * 비밀번호 변경 — 서버가 모든 기기 세션을 끊고 바꾼 기기에 새 토큰을 줌
 * 새 토큰을 저장하지 않으면 바꾼 기기도 다음 재발급에서 로그아웃
 */
describe('authApi.updatePassword', () => {
  const originalAdapter = apiClient.defaults.adapter;

  beforeEach(() => {
    localStorage.setItem('accessToken', 'old-access');
    localStorage.setItem('refreshToken', 'old-refresh');
    apiClient.defaults.adapter = async (config) => ({
      data: { data: { accessToken: 'new-access', refreshToken: 'new-refresh' } },
      status: 200, statusText: '', headers: {}, config,
    });
  });

  afterEach(() => {
    apiClient.defaults.adapter = originalAdapter;
    localStorage.clear();
  });

  it('응답으로 받은 새 토큰을 저장', async () => {
    await authApi.updatePassword('Old1234!', 'New1234!');

    expect(localStorage.getItem('accessToken')).toBe('new-access');
    expect(localStorage.getItem('refreshToken')).toBe('new-refresh');
  });
});
