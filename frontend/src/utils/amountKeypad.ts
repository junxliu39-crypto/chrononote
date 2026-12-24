const MAX_INT_DIGITS = 10

export function applyKeypadKey(current: string, key: string): string {
  const val = current || '0'
  if (key === 'CLEAR') return '0'
  if (key === 'BACKSPACE') {
    if (val.length <= 1) return '0'
    return val.slice(0, -1)
  }
  if (key === '.') {
    if (val.includes('.')) return val
    return `${val}.`
  }
  if (!/^\d$/.test(key)) return val

  if (val.includes('.')) {
    const [, dec = ''] = val.split('.')
    if (dec.length >= 2) return val
    return `${val}${key}`
  }
  if (val === '0') {
    return key
  }
  if (val.length >= MAX_INT_DIGITS) {
    return val
  }
  return `${val}${key}`
}
