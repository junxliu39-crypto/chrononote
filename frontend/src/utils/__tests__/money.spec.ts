import { describe, it, expect } from 'vitest'
import { formatMoney } from '../money'

describe('formatMoney', () => {
  it('formats decimal strings with thousands separators and 2 decimals', () => {
    expect(formatMoney('1234.5')).toBe('1,234.50')
    expect(formatMoney('-25.5')).toBe('-25.50')
    expect(formatMoney(0)).toBe('0.00')
  })

  it('supports signed income/expense/transfer formatting', () => {
    expect(formatMoney('100.00', { signed: true, type: 'EXPENSE' })).toBe('-100.00')
    expect(formatMoney('200.00', { signed: true, type: 'INCOME' })).toBe('+200.00')
    expect(formatMoney('50.00', { signed: true, type: 'TRANSFER' })).toBe('50.00')
  })

  it('masks amounts when hidden is true', () => {
    expect(formatMoney('500.00', { hidden: true })).toBe('****')
  })
})
