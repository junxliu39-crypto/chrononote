import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios'
import type { ApiResponse } from '@/types/api'
import type { AuthTokenVO } from '@/types/domain'
import { storage } from '@/utils/storage'

export interface HttpError extends Error {
  status?: number
  code?: number
}

const AUTH_SKIP_PATHS = [
  '/auth/login',
  '/auth/register',
  '/auth/refresh',
  '/auth/wechat/config',
  '/auth/wechat/login',
  '/auth/sms/send',
  '/auth/phone/register',
  '/auth/phone/login'
]

export const http = axios.create({
  baseURL: '/api',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' }
})

let refreshPromise: Promise<string | null> | null = null

async function runSingleFlightRefresh(): Promise<string | null> {
  if (refreshPromise) return refreshPromise
  const rt = storage.getRefreshToken()
  if (!rt) return null

  refreshPromise = axios
    .post<ApiResponse<AuthTokenVO>>('/api/auth/refresh', { refreshToken: rt })
    .then((res) => {
      const tokens = res.data?.data
      if (tokens?.accessToken && tokens?.refreshToken) {
        storage.setAccessToken(tokens.accessToken)
        storage.setRefreshToken(tokens.refreshToken)
        return tokens.accessToken
      }
      return null
    })
    .catch(() => {
      storage.clearTokens()
      return null
    })
    .finally(() => {
      refreshPromise = null
    })

  return refreshPromise
}

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = storage.getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ApiResponse<unknown>>) => {
    const original = error.config as (InternalAxiosRequestConfig & { _retried?: boolean }) | undefined
    const status = error.response?.status
    const url = original?.url || ''
    const isAuthPath = AUTH_SKIP_PATHS.some((p) => url.includes(p))

    if (status === 401 && original && !original._retried && !isAuthPath) {
      original._retried = true
      const newToken = await runSingleFlightRefresh()
      if (newToken) {
        original.headers.Authorization = `Bearer ${newToken}`
        return http(original)
      }
      if (window.location.pathname !== '/login' && window.location.pathname !== '/register') {
        window.location.assign('/login')
      }
    }

    const msg = error.response?.data?.message || error.message || '网络请求失败，请稍后重试'
    const err = new Error(msg) as HttpError
    err.status = status
    err.code = error.response?.data?.code ?? status
    return Promise.reject(err)
  }
)

export async function unwrap<T>(promise: Promise<{ data: ApiResponse<T> }>): Promise<T> {
  const res = await promise
  return res.data.data
}
