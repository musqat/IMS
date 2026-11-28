import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import MainError from './(main)/error';
import GlobalError from './global-error';

/** 렌더 예외 경계 두 곳의 재시도 화면 · 에러 원문 숨김 확인 */
const boundaries = [
  ['인증 화면 경계', MainError],
  ['루트 경계', GlobalError],
] as const;

describe.each(boundaries)('%s', (_, Boundary) => {
  const error = new Error('column "secret_col" does not exist');

  beforeEach(() => {
    // 경계 로그와 html 중첩 경고의 출력 숨김
    vi.spyOn(console, 'error').mockImplementation(() => {});
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('안내 문구와 재시도 버튼 표시', () => {
    render(<Boundary error={error} reset={() => {}} />);

    expect(screen.getByText('문제가 발생했습니다')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeInTheDocument();
  });

  it('에러 원문 비표시', () => {
    render(<Boundary error={error} reset={() => {}} />);

    expect(screen.queryByText(/secret_col/)).not.toBeInTheDocument();
  });

  it('재시도 버튼 클릭 시 reset 호출', async () => {
    const reset = vi.fn();
    render(<Boundary error={error} reset={reset} />);

    await userEvent.click(screen.getByRole('button', { name: '다시 시도' }));

    expect(reset).toHaveBeenCalledOnce();
  });
});
