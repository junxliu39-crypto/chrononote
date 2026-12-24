import { describe, it, expect } from 'vitest'
import { createIdempotencyKey } from '../idempotency'

describe('createIdempotencyKey', () => {
  it('returns distinct non-empty UUID-like strings', () => {
    const a = createIdempotencyKey()
    const b = createIdempotencyKey()
    expect(a.length).toBeGreaterThanOrEqual(16)
    expect(b.length).toBeGreaterThanOrEqual(16)
    expect(a).not.toBe(b)
  })
})
