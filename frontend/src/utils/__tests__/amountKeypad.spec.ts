import { describe, it, expect } from 'vitest'
import { applyKeypadKey } from '../amountKeypad'

describe('applyKeypadKey', () => {
  it('replaces leading zero with digit and enforces single dot', () => {
    expect(applyKeypadKey('0', '5')).toBe('5')
    expect(applyKeypadKey('0', '0')).toBe('0')
    expect(applyKeypadKey('12', '.')).toBe('12.')
    expect(applyKeypadKey('12.3', '.')).toBe('12.3')
  })

  it('caps decimals at 2 digits and supports backspace/clear', () => {
    expect(applyKeypadKey('12.34', '5')).toBe('12.34')
    expect(applyKeypadKey('12.3', 'BACKSPACE')).toBe('12.')
    expect(applyKeypadKey('5', 'BACKSPACE')).toBe('0')
    expect(applyKeypadKey('123.45', 'CLEAR')).toBe('0')
  })
})
