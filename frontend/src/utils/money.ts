import type { TransactionType } from '@/types/domain'

export interface FormatMoneyOptions {
  signed?: boolean
  type?: TransactionType
  hidden?: boolean
}

export function formatMoney(
  value: string | number | null | undefined,
  options: FormatMoneyOptions = {}
): string {
  if (options.hidden) {
    return '****'
  }
  const raw = value === null || value === undefined || value === '' ? 0 : Number(value)
  if (!Number.isFinite(raw)) {
    return '0.00'
  }
  const abs = Math.abs(raw)
  const [intPart, decPart] = abs.toFixed(2).split('.')
  const withCommas = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  const formatted = `${withCommas}.${decPart}`

  if (options.signed && options.type) {
    if (options.type === 'INCOME') return `+${formatted}`
    if (options.type === 'EXPENSE') return `-${formatted}`
    return formatted
  }
  return raw < 0 ? `-${formatted}` : formatted
}

export function parseMoneyNumber(value: string | number | null | undefined): number {
  const n = value === null || value === undefined || value === '' ? 0 : Number(value)
  return Number.isFinite(n) ? n : 0
}
