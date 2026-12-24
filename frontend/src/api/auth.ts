import { http, unwrap } from './http'
import type { AuthTokenVO, PhoneLoginType, SmsScene, SmsSendVO, UserVO, WeChatConfigVO } from '@/types/domain'

export const authApi = {
  register: (payload: { username: string; password: string; nickname?: string }) =>
    unwrap<AuthTokenVO>(http.post('/auth/register', payload)),
  login: (payload: { username: string; password: string }) =>
    unwrap<AuthTokenVO>(http.post('/auth/login', payload)),
  getWeChatConfig: () => unwrap<WeChatConfigVO>(http.get('/auth/wechat/config')),
  wechatLogin: (payload: { code: string; nickname?: string; avatarUrl?: string }) =>
    unwrap<AuthTokenVO>(http.post('/auth/wechat/login', payload)),
  sendSms: (payload: { phone: string; scene: SmsScene }) =>
    unwrap<SmsSendVO>(http.post('/auth/sms/send', payload)),
  phoneRegister: (payload: { phone: string; code: string; password: string; nickname?: string }) =>
    unwrap<AuthTokenVO>(http.post('/auth/phone/register', payload)),
  phoneLogin: (payload: { phone: string; loginType: PhoneLoginType; code?: string; password?: string }) =>
    unwrap<AuthTokenVO>(http.post('/auth/phone/login', payload)),
  logout: (refreshToken?: string) => unwrap<void>(http.post('/auth/logout', { refreshToken })),
  getProfile: () => unwrap<UserVO>(http.get('/auth/profile')),
  updateProfile: (payload: { nickname?: string; email?: string; timezone?: string }) =>
    unwrap<UserVO>(http.put('/auth/profile', payload)),
  changePassword: (payload: { oldPassword?: string; newPassword: string }) =>
    unwrap<void>(http.put('/auth/password', payload))
}
