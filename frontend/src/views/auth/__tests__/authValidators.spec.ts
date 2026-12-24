import { describe, it, expect } from 'vitest'
import { isValidPhone, isValidSmsCode, isValidPassword } from '@/utils/authValidators'

describe('authValidators', () => {
  it('validates mainland China 11-digit phone numbers', () => {
    expect(isValidPhone('13800138000')).toBe(true)
    expect(isValidPhone('19912345678')).toBe(true)
    expect(isValidPhone('12345')).toBe(false)
    expect(isValidPhone('23800138000')).toBe(false)
  })

  it('validates 6-digit SMS codes', () => {
    expect(isValidSmsCode('123456')).toBe(true)
    expect(isValidSmsCode('12ab56')).toBe(false)
    expect(isValidSmsCode('12345')).toBe(false)
  })

  it('validates password length 6..64', () => {
    expect(isValidPassword('Pass12')).toBe(true)
    expect(isValidPassword('123')).toBe(false)
    expect(isValidPassword('a'.repeat(65))).toBe(false)
  })
})
