import { describe, expect, it } from 'vitest';
import { toMovementCounterparty } from './movementCounterparty';

const options = [
  { id: 10, name: '비전전자' },
  { id: 11, name: '소매 채널' },
];

describe('toMovementCounterparty', () => {
  it('빈 입력 - 상대 없음', () => {
    expect(toMovementCounterparty('', options)).toBeUndefined();
    expect(toMovementCounterparty('   ', options)).toBeUndefined();
  });

  it('목록에 있는 이름 - 그 줄의 id만', () => {
    expect(toMovementCounterparty(' 소매 채널 ', options)).toEqual({ id: 11 });
  });

  it('목록에 없는 이름 - 공백을 뺀 새 이름만', () => {
    expect(toMovementCounterparty(' 온라인몰 ', options)).toEqual({ name: '온라인몰' });
  });

  it('일부만 같은 이름은 새 이름으로 취급', () => {
    expect(toMovementCounterparty('소매', options)).toEqual({ name: '소매' });
  });
});
