import type { CounterpartyOptionResponse, MovementCounterparty } from '@/lib/types';

/**
 * 입력한 이름을 입출고 요청의 상대로 변환
 * 목록에 같은 이름이 있으면 그 줄의 id, 없으면 새 이름, 비었으면 상대 없음
 */
export function toMovementCounterparty(
  text: string,
  options: CounterpartyOptionResponse[],
): MovementCounterparty | undefined {
  const name = text.trim();
  if (name.length === 0) return undefined;
  const found = options.find((o) => o.name === name);
  return found ? { id: found.id } : { name };
}
