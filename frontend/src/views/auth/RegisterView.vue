<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showFailToast, showSuccessToast, showToast } from 'vant'
import { authApi } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { useBookStore } from '@/stores/book'
import { isValidPassword, isValidPhone, isValidSmsCode } from '@/utils/authValidators'

const router = useRouter()
const userStore = useUserStore()
const bookStore = useBookStore()

const activeTab = ref<'phone' | 'account'>('phone')
const loading = ref(false)
const sendingSms = ref(false)

// Phone register
const phone = ref('')
const smsCode = ref('')
const phonePassword = ref('')
const phoneNickname = ref('')
const devCodeHint = ref('')
const countdown = ref(0)
let timer: number | null = null

// Account register
const username = ref('')
const accountPassword = ref('')
const accountNickname = ref('')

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

async function handleSendSms() {
  if (!isValidPhone(phone.value)) {
    showToast('请输入正确的11位手机号')
    return
  }
  if (countdown.value > 0 || sendingSms.value) return
  sendingSms.value = true
  try {
    const res = await authApi.sendSms({ phone: phone.value.trim(), scene: 'REGISTER' })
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

async function handlePhoneRegister() {
  if (!isValidPhone(phone.value)) {
    showToast('请输入正确的11位手机号')
    return
  }
  if (!isValidSmsCode(smsCode.value)) {
    showToast('请输入6位数字验证码')
    return
  }
  if (!isValidPassword(phonePassword.value)) {
    showToast('请设置6~64位密码')
    return
  }
  loading.value = true
  try {
    const tokens = await authApi.phoneRegister({
      phone: phone.value.trim(),
      code: smsCode.value.trim(),
      password: phonePassword.value,
      nickname: phoneNickname.value.trim() || undefined
    })
    userStore.setSession(tokens)
    await bookStore.fetchBooks().catch(() => {})
    showSuccessToast('注册成功，已初始化默认账本')
    router.replace('/home')
  } catch (err: any) {
    showFailToast(err.message || '注册失败')
  } finally {
    loading.value = false
  }
}

async function handleAccountRegister() {
  if (username.value.trim().length < 3) {
    showToast('用户名至少3位')
    return
  }
  if (!isValidPassword(accountPassword.value)) {
    showToast('请设置6~64位密码')
    return
  }
  loading.value = true
  try {
    const tokens = await authApi.register({
      username: username.value.trim(),
      password: accountPassword.value,
      nickname: accountNickname.value.trim() || undefined
    })
    userStore.setSession(tokens)
    await bookStore.fetchBooks().catch(() => {})
    showSuccessToast('注册成功，已初始化默认账本')
    router.replace('/home')
  } catch (err: any) {
    showFailToast(err.message || '注册失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="reg-page">
    <van-nav-bar title="注册拾光记账" left-arrow @click-left="router.push('/login')" />

    <div class="reg-body">
      <div class="cn-card">
        <van-tabs v-model:active="activeTab" color="#1E4E79">
          <van-tab title="手机注册" name="phone">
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
              <van-field v-model="phonePassword" type="password" label="设置密码" placeholder="6~64位密码" />
              <van-field v-model="phoneNickname" label="昵称" placeholder="选填，默认使用手机尾号" maxlength="32" />
              <van-button block round type="primary" color="#1E4E79" class="submit-btn" :loading="loading" @click="handlePhoneRegister">
                完成手机注册
              </van-button>
            </div>
          </van-tab>

          <van-tab title="账号注册" name="account">
            <div class="form-gap">
              <van-field v-model="username" label="用户名" placeholder="3~64位用户名" maxlength="64" />
              <van-field v-model="accountPassword" type="password" label="设置密码" placeholder="6~64位密码" />
              <van-field v-model="accountNickname" label="昵称" placeholder="选填" maxlength="32" />
              <van-button block round type="primary" color="#1E4E79" class="submit-btn" :loading="loading" @click="handleAccountRegister">
                完成账号注册
              </van-button>
            </div>
          </van-tab>
        </van-tabs>
      </div>

      <div class="back-wx">
        <van-button block round plain color="#07C160" @click="router.push('/login')">
          返回微信一键登录
        </van-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.reg-page {
  min-height: 100vh;
  background: var(--cn-bg);
}
.reg-body {
  padding: 16px;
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
  margin-top: 16px;
}
.back-wx {
  margin-top: 18px;
}
</style>
