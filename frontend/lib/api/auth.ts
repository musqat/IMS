import { apiClient, unwrapAs } from './client';
import type { LoginResponse, UserResponse } from '../types';

export const authApi = {
  login: (email: string, password: string): Promise<LoginResponse> =>
    apiClient.post('/users/login', { email, password }).then(unwrapAs<LoginResponse>()),

  // 회원가입 즉시 로그인 — 백엔드가 accessToken/refreshToken 바로 반환
  register: (email: string, password: string, companyName: string): Promise<LoginResponse> =>
    apiClient.post('/users/register', { email, password, companyName }).then(unwrapAs<LoginResponse>()),

  // 서버가 리프레시 토큰의 세션 ID로 이 기기 세션만 삭제
  logout: (): Promise<void> =>
    apiClient
      .post('/users/logout', null, {
        headers: { Authorization: `Bearer ${localStorage.getItem('refreshToken') ?? ''}` },
      })
      .then(unwrapAs<void>()),

  getMe: (): Promise<UserResponse> =>
    apiClient.get('/users/me').then(unwrapAs<UserResponse>()),

  updateCompanyName: (companyName: string): Promise<UserResponse> =>
    apiClient.patch('/users/me/company-name', { companyName }).then(unwrapAs<UserResponse>()),

  // 서버가 모든 기기 세션을 끊고 이 기기에 새 토큰을 줌. 저장해야 이 기기 로그인이 이어짐
  updatePassword: (currentPassword: string, newPassword: string): Promise<void> =>
    apiClient
      .patch('/users/me/password', { currentPassword, newPassword })
      .then(unwrapAs<LoginResponse>())
      .then((tokens) => {
        localStorage.setItem('accessToken', tokens.accessToken);
        localStorage.setItem('refreshToken', tokens.refreshToken);
      }),
};
