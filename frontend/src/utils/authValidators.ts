const PHONE_RE = /^1[3-9]\d{9}$/
const SMS_CODE_RE = /^\d{6}$/

export function isValidPhone(phone: string): boolean {
  return PHONE_RE.test(phone.trim())
}

export function isValidSmsCode(code: string): boolean {
  return SMS_CODE_RE.test(code.trim())
}

export function isValidPassword(password: string): boolean {
  return password.length >= 6 && password.length <= 64
}
