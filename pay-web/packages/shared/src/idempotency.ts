/**
 * 请求 ID / 幂等键生成（12 §2、§4；F11 §4.2）。
 *
 * `crypto.randomUUID` 在非 localhost 的 http 页面不可用，必须有降级实现；
 * 幂等键必须在用户点击那一刻生成，并持到结果确定。
 */

type UuidSource = (() => string) | undefined

function defaultUuidSource(): UuidSource {
  const source = globalThis.crypto
  if (source && typeof source.randomUUID === 'function') {
    return () => source.randomUUID()
  }
  return undefined
}

/** 生成带前缀的 ID；uuid 源可注入以便单测覆盖降级分支。 */
export function createId(prefix: string, uuidSource: UuidSource = defaultUuidSource()): string {
  if (uuidSource) {
    return `${prefix}_${uuidSource()}`
  }
  const time = Date.now().toString(36)
  const random = Math.random().toString(36).slice(2, 10)
  return `${prefix}_${time}${random}`
}

/** `X-Request-Id`：每次请求必须携带（12 §2.1）。 */
export function createRequestId(uuidSource?: UuidSource): string {
  return createId('req', uuidSource)
}

/** `Idempotency-Key`：下单/退款/分账写操作使用（12 §4）。 */
export function createIdempotencyKey(uuidSource?: UuidSource): string {
  return createId('idem', uuidSource)
}
