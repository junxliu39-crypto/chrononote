import dayjs from 'dayjs'

export function todayDate(): string {
  return dayjs().format('YYYY-MM-DD')
}

export function nowDateTime(): string {
  return dayjs().format('YYYY-MM-DD HH:mm:ss')
}

export function currentMonthRange(monthStr?: string): { startDate: string; endDate: string; label: string; value: string } {
  const base = monthStr ? dayjs(`${monthStr}-01`) : dayjs().startOf('month')
  return {
    startDate: base.startOf('month').format('YYYY-MM-DD'),
    endDate: base.endOf('month').format('YYYY-MM-DD'),
    label: base.format('YYYY年MM月'),
    value: base.format('YYYY-MM')
  }
}

export function shiftMonth(monthStr: string, delta: number): string {
  return dayjs(`${monthStr}-01`).add(delta, 'month').format('YYYY-MM')
}

export function formatShortDate(dateTimeStr: string): string {
  const d = dayjs(dateTimeStr)
  if (!d.isValid()) return dateTimeStr
  const today = dayjs().format('YYYY-MM-DD')
  const yesterday = dayjs().subtract(1, 'day').format('YYYY-MM-DD')
  const datePart = d.format('YYYY-MM-DD')
  if (datePart === today) return `今天 · ${d.format('MM月DD日')}`
  if (datePart === yesterday) return `昨天 · ${d.format('MM月DD日')}`
  return d.format('YYYY年MM月DD日')
}

export function formatTime(dateTimeStr: string): string {
  const d = dayjs(dateTimeStr)
  return d.isValid() ? d.format('HH:mm') : ''
}
