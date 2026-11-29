/** 같은 요청의 한 번 처리용 헤더 */
export const IDEMPOTENCY_HEADER = 'Idempotency-Key';

export interface IdempotencyKeys {
  /** 같은 내용을 다시 보내면 같은 키, 내용이 바뀌면 새 키 */
  keyFor: (payload: unknown) => string | undefined;
  /** 성공 뒤 비움. 다음 요청은 새 키 */
  clear: () => void;
}

/** 키 생성 불가(보안 컨텍스트 아님) 시 키 없이 전송. 서버는 기존대로 처리 */
const randomKey = (): string | undefined => globalThis.crypto?.randomUUID?.();

/** 요청 키 보관. 응답 지연 뒤 같은 내용 재전송에 같은 키 */
export function createIdempotencyKeys(generate: () => string | undefined = randomKey): IdempotencyKeys {
  let last: { payload: string; key: string | undefined } | null = null;
  return {
    keyFor(payload) {
      const serialized = JSON.stringify(payload);
      if (last === null || last.payload !== serialized) {
        last = { payload: serialized, key: generate() };
      }
      return last.key;
    },
    clear() {
      last = null;
    },
  };
}

/** 키가 있으면 헤더를 싣는 axios 설정 */
export const withIdempotencyKey = (key?: string) =>
  key ? { headers: { [IDEMPOTENCY_HEADER]: key } } : undefined;
