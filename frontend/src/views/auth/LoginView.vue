<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast, showToast } from 'vant'
import { authApi } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { useBookStore } from '@/stores/book'
import { isValidPassword, isValidPhone, isValidSmsCode } from '@/utils/authValidators'
import type { WeChatConfigVO } from '@/types/domain'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const bookStore = useBookStore()

const wechatConfig = ref<WeChatConfigVO | null>(null)
const configError = ref('')
const sendingSms = ref(false)
const showWeChatPopup = ref(false)
const mockNickname = ref('拾光微信用户')
const loading = ref(false)

// More methods: '' | 'phone' | 'account'
const activeMethod = ref<'' | 'phone' | 'account'>('')
const phoneTab = ref<'SMS_CODE' | 'PASSWORD'>('SMS_CODE')

// Phone login form
const phone = ref('')
const smsCode = ref('')
const phonePassword = ref('')
const devCodeHint = ref('')
const countdown = ref(0)
let timer: number | null = null

// Account login form
const username = ref('')
const accountPassword = ref('')

onMounted(async () => {
  try {
    wechatConfig.value = await authApi.getWeChatConfig()
  } catch (err: any) {
    configError.value = err?.message || '获取微信登录配置失败'
  }
  const code = route.query.code
  if (typeof code === 'string' && code.trim()) {
    await completeWeChatLogin(code.trim())
  }
})

onBeforeUnmount(() => {
  if (timer) window.clearInterval(timer)
})

function startCountdown(seconds: number) {
  countdown.value = seconds
  if (timer) window.clearInterval(timer)
  timer = window.setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0 && timer) {
      window.clearInterval(timer)
      timer = null
    }
  }, 1000)
}

async function finishLogin(isNewUser?: boolean | null) {
  try {
    await bookStore.fetchBooks()
  } catch {
    // HomeView will retry
  }
  showSuccessToast(isNewUser ? '欢迎加入拾光记账' : '登录成功')
  const rawRedirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
  const safeRedirect = rawRedirect.startsWith('/') && !rawRedirect.startsWith('//') && !rawRedirect.startsWith('/login')
    ? rawRedirect
    : '/home'
  router.replace(safeRedirect)
}

async function handleWeChatClick() {
  if (!wechatConfig.value) {
    try {
      wechatConfig.value = await authApi.getWeChatConfig()
      configError.value = ''
    } catch (err: any) {
      showFailToast(err?.message || '获取微信登录配置失败，请使用其他方式登录')
      return
    }
  }
  if (wechatConfig.value.mode.toLowerCase() === 'oauth') {
    if (!wechatConfig.value.authorizeUrl) {
      showFailToast('微信授权地址未配置，请联系管理员或使用手机登录')
      return
    }
    window.location.href = wechatConfig.value.authorizeUrl
    return
  }
  showWeChatPopup.value = true
}

async function confirmMockWeChatLogin() {
  const safeName = mockNickname.value.trim() || '拾光微信用户'
  const stableCode = `mock_wx_${safeName}`
  await completeWeChatLogin(stableCode, safeName)
}

async function completeWeChatLogin(code: string, nickname?: string) {
  loading.value = true
  try {
    const tokens = await authApi.wechatLogin({ code, nickname })
    userStore.setSession(tokens)
    showWeChatPopup.value = false
    await finishLogin(tokens.isNewUser)
  } catch (err: any) {
    showFailToast(err.message || '微信登录失败')
  } finally {
    loading.value = false
  }
}

async function handleSendSms() {
  if (!isValidPhone(phone.value)) {
    showToast('请输入正确的11位手机号')
    return
  }
  if (countdown.value > 0 || sendingSms.value) return
  sendingSms.value = true
  try {
    const res = await authApi.sendSms({ phone: phone.value.trim(), scene: 'LOGIN' })
    devCodeHint.value = res.devCode || ''
    if (res.devCode) {
      smsCode.value = res.devCode
    }
    startCountdown(res.cooldownSeconds || 60)
    showSuccessToast('验证码已发送')
  } catch (err: any) {
    showFailToast(err?.message || '发送失败')
  } finally {
    sendingSms.value = false
  }
}

async function handlePhoneLogin() {
  if (!isValidPhone(phone.value)) {
    showToast('请输入正确的11位手机号')
    return
  }
  if (phoneTab.value === 'SMS_CODE' && !isValidSmsCode(smsCode.value)) {
    showToast('请输入6位数字验证码')
    return
  }
  if (phoneTab.value === 'PASSWORD' && !isValidPassword(phonePassword.value)) {
    showToast('请输入6~64位密码')
    return
  }
  loading.value = true
  try {
    const tokens = await authApi.phoneLogin({
      phone: phone.value.trim(),
      loginType: phoneTab.value,
      code: phoneTab.value === 'SMS_CODE' ? smsCode.value.trim() : undefined,
      password: phoneTab.value === 'PASSWORD' ? phonePassword.value : undefined
    })
    userStore.setSession(tokens)
    await finishLogin(false)
  } catch (err: any) {
    showFailToast(err.message || '登录失败')
  } finally {
    loading.value = false
  }
}

async function handleAccountLogin() {
  if (!username.value.trim() || !accountPassword.value) {
    showToast('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const tokens = await authApi.login({
      username: username.value.trim(),
      password: accountPassword.value
    })
    userStore.setSession(tokens)
    await finishLogin(false)
  } catch (err: any) {
    showFailToast(err.message || '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <div class="brand-hero">
      <div class="brand-badge">拾</div>
      <h1 class="brand-title">拾光记账</h1>
      <p class="brand-sub">记录每一笔流光，清晰掌控个人账本</p>
    </div>

    <div class="auth-body">
      <van-button
        block
        round
        class="wechat-btn"
        :loading="loading && !activeMethod"
        :disabled="loading"
        @click="handleWeChatClick"
      >
        <van-icon name="wechat" size="20" style="margin-right: 6px; vertical-align: -4px" />
        微信一键登录
      </van-button>

      <div class="more-divider">
        <span>更多方式</span>
      </div>

      <div class="method-pills">
        <button
          type="button"
          class="method-pill"
          :class="{ active: activeMethod === 'phone' }"
          @click="activeMethod = activeMethod === 'phone' ? '' : 'phone'"
        >
          <van-icon name="phone-o" /> 手机登录
        </button>
        <button
          type="button"
          class="method-pill"
          @click="router.push('/register')"
        >
          <van-icon name="add-o" /> 手机注册
        </button>
        <button
          type="button"
          class="method-pill"
          :class="{ active: activeMethod === 'account' }"
          @click="activeMethod = activeMethod === 'account' ? '' : 'account'"
        >
          <van-icon name="user-o" /> 账号登录
        </button>
      </div>

      <!-- Phone login card -->
      <div v-if="activeMethod === 'phone'" class="cn-card method-card">
        <van-tabs v-model:active="phoneTab" shrink color="#1E4E79">
          <van-tab title="验证码登录" name="SMS_CODE">
            <div class="form-gap">
              <van-field v-model="phone" type="tel" maxlength="11" label="手机号" placeholder="请输入11位手机号" />
              <van-field v-model="smsCode" type="digit" maxlength="6" label="验证码" placeholder="6位验证码">
                <template #button>
                  <van-button size="small" plain type="primary" :loading="sendingSms" :disabled="countdown > 0 || sendingSms" @click="handleSendSms">
                    {{ countdown > 0 ? `${countdown}s` : '获取验证码' }}
                  </van-button>
                </template>
              </van-field>
              <div v-if="devCodeHint" class="dev-code-chip">
                开发环境验证码：<strong>{{ devCodeHint }}</strong>（已自动填充）
              </div>
              <van-button block round type="primary" color="#1E4E79" class="submit-btn" :loading="loading" @click="handlePhoneLogin">
                手机号登录
              </van-button>
            </div>
          </van-tab>
          <van-tab title="密码登录" name="PASSWORD">
            <div class="form-gap">
              <van-field v-model="phone" type="tel" maxlength="11" label="手机号" placeholder="请输入11位手机号" />
              <van-field v-model="phonePassword" type="password" label="密码" placeholder="请输入密码" />
              <van-button block round type="primary" color="#1E4E79" class="submit-btn" :loading="loading" @click="handlePhoneLogin">
                密码登录
              </van-button>
            </div>
          </van-tab>
        </van-tabs>
      </div>

      <!-- Username login card -->
      <div v-if="activeMethod === 'account'" class="cn-card method-card">
        <van-field v-model="username" label="用户名" placeholder="请输入用户名" />
        <van-field v-model="accountPassword" type="password" label="密码" placeholder="请输入密码" />
        <van-button block round type="primary" color="#1E4E79" class="submit-btn" :loading="loading" @click="handleAccountLogin">
          登录
        </van-button>
      </div>

      <p class="auth-footer">
        首次使用微信一键登录或手机注册，将自动创建默认账本、4个账户与常用分类。
      </p>
    </div>

    <!-- Mock WeChat Authorization Popup -->
    <van-popup v-model:show="showWeChatPopup" round position="bottom" :style="{ padding: '20px 18px 28px' }">
      <div class="wx-popup-title">
        <van-icon name="wechat" color="#07C160" size="24" />
        <span>模拟微信一键授权（本地模式）</span>
      </div>
      <p class="cn-muted" style="margin: 8px 0 14px">
        当前处于本地开发 Mock 模式，可直接使用默认微信账号体验一键登录，或输入昵称模拟不同微信用户。
      </p>
      <van-field v-model="mockNickname" label="微信昵称" placeholder="拾光微信用户" maxlength="32" />
      <van-button block round class="wechat-btn" style="margin-top: 16px" :loading="loading" @click="confirmMockWeChatLogin">
        同意授权并登录
      </van-button>
    </van-popup>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  background: linear-gradient(180deg, #1E4E79 0%, #2563EB 32%, #F4F6F9 32.1%, #F4F6F9 100%);
  display: flex;
  flex-direction: column;
}
.brand-hero {
  padding: 58px 24px 44px;
  text-align: center;
  color: #fff;
}
.brand-badge {
  width: 60px;
  height: 60px;
  margin: 0 auto 12px;
  border-radius: 18px;
  background: linear-gradient(135deg, #F59E0B, #D99B26);
  color: #fff;
  font-size: 30px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 8px 20px rgba(217, 155, 38, 0.4);
}
.brand-title {
  margin: 0;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: 1px;
}
.brand-sub {
  margin: 6px 0 0;
  font-size: 13px;
  opacity: 0.9;
}
.auth-body {
  padding: 18px 20px 32px;
  flex: 1;
}
.wechat-btn {
  background: #07C160;
  border-color: #07C160;
  color: #fff;
  font-size: 16px;
  font-weight: 600;
  height: 48px;
  box-shadow: 0 8px 18px rgba(7, 193, 96, 0.25);
}
.more-divider {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 26px 0 16px;
  color: #6B7280;
  font-size: 12px;
}
.more-divider::before,
.more-divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: #E5E7EB;
}
.method-pills {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}
.method-pill {
  border: 1px solid #E5E7EB;
  background: #fff;
  color: #374151;
  border-radius: 12px;
  padding: 11px 6px;
  font-size: 13px;
  font-weight: 500;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  cursor: pointer;
}
.method-pill.active {
  border-color: var(--cn-primary);
  background: var(--cn-primary-soft);
  color: var(--cn-primary);
  font-weight: 600;
}
.method-card {
  margin-top: 14px;
}
.form-gap {
  margin-top: 8px;
}
.dev-code-chip {
  margin: 8px 14px 0;
  padding: 6px 10px;
  border-radius: 8px;
  background: #FEF3C7;
  color: #92400E;
  font-size: 12px;
}
.submit-btn {
  margin-top: 14px;
}
.auth-footer {
  margin-top: 24px;
  text-align: center;
  font-size: 12px;
  color: #6B7280;
  line-height: 1.6;
}
.wx-popup-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 600;
}
</style>
