import { describe, expect, it } from 'vitest';
import { IDEMPOTENCY_HEADER, createIdempotencyKeys, withIdempotencyKey } from './idempotency';

/**
 * 같은 내용 재전송에 같은 요청 키. 재고 이중 변동 방지
 */
describe('createIdempotencyKeys', () => {
  const sequence = () => {
    let n = 0;
    return () => `key-${++n}`;
  };

  it('같은 내용 재전송 - 같은 키', () => {
    const keys = createIdempotencyKeys(sequence());

    expect(keys.keyFor({ itemId: 1, quantity: 5 })).toBe('key-1');
    expect(keys.keyFor({ itemId: 1, quantity: 5 })).toBe('key-1');
  });

  it('내용 변경 - 새 키', () => {
    const keys = createIdempotencyKeys(sequence());

    keys.keyFor({ itemId: 1, quantity: 5 });

    expect(keys.keyFor({ itemId: 1, quantity: 6 })).toBe('key-2');
  });

  it('성공 후 비움 - 같은 내용도 새 키', () => {
    const keys = createIdempotencyKeys(sequence());

    keys.keyFor({ itemId: 1, quantity: 5 });
    keys.clear();

    expect(keys.keyFor({ itemId: 1, quantity: 5 })).toBe('key-2');
  });

  it('키 생성 불가 - 헤더 없이 전송', () => {
    const keys = createIdempotencyKeys(() => undefined);

    const key = keys.keyFor({ itemId: 1 });

    expect(key).toBeUndefined();
    expect(withIdempotencyKey(key)).toBeUndefined();
  });

  it('키 있음 - 요청 헤더에 포함', () => {
    expect(withIdempotencyKey('key-1')).toEqual({ headers: { [IDEMPOTENCY_HEADER]: 'key-1' } });
  });
});
