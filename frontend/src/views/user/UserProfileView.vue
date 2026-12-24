<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showFailToast, showSuccessToast } from 'vant'
import { useUserStore } from '@/stores/user'
import { useBookStore } from '@/stores/book'
import { authApi } from '@/api/auth'
import { exportApi } from '@/api/export'

const router = useRouter()
const userStore = useUserStore()
const bookStore = useBookStore()

const showProfile = ref(false)
const showPwd = ref(false)

const profileForm = reactive({ nickname: '', email: '' })
const pwdForm = reactive({ oldPassword: '', newPassword: '' })

async function load() {
  try {
    await userStore.loadProfile()
  } catch (err: any) {
    showFailToast(err.message || '加载资料失败')
  }
}

function openProfile() {
  profileForm.nickname = userStore.user?.nickname || ''
  profileForm.email = userStore.user?.email || ''
  showProfile.value = true
}

async function saveProfile() {
  try {
    await authApi.updateProfile({
      nickname: profileForm.nickname.trim() || undefined,
      email: profileForm.email.trim()
    })
    await userStore.loadProfile()
    showProfile.value = false
    showSuccessToast('资料已更新')
  } catch (err: any) {
    showFailToast(err.message || '保存失败')
  }
}

function openPwd() {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  showPwd.value = true
}

async function savePwd() {
  if (pwdForm.newPassword.length < 6) {
    showFailToast('新密码至少6位')
    return
  }
  try {
    await authApi.changePassword({
      oldPassword: userStore.user?.hasPassword ? pwdForm.oldPassword : undefined,
      newPassword: pwdForm.newPassword
    })
    showPwd.value = false
    showSuccessToast(userStore.user?.hasPassword ? '密码已更新，请重新登录' : '密码设置成功，请重新登录')
    await userStore.logout()
    router.replace('/login')
  } catch (err: any) {
    showFailToast(err.message || '修改失败')
  }
}

async function quickExport(format: 'csv' | 'xlsx') {
  if (!bookStore.books.length) await bookStore.fetchBooks()
  const bookId = bookStore.activeBook?.id
  if (!bookId) return
  try {
    await exportApi.downloadTransactions({ bookId }, format)
    showSuccessToast(`已导出 ${format.toUpperCase()}`)
  } catch (err: any) {
    showFailToast(err.message || '导出失败')
  }
}

async function handleLogout() {
  try {
    await showConfirmDialog({ title: '确认退出登录？' })
    await userStore.logout()
    router.replace('/login')
  } catch {
    // cancelled
  }
}

onMounted(load)
</script>

<template>
  <div class="cn-page cn-page-with-tabbar">
    <div class="user-hero">
      <div class="avatar">{{ (userStore.user?.nickname || '拾').slice(0, 1) }}</div>
      <div>
        <div class="u-name">{{ userStore.user?.nickname || '拾光用户' }}</div>
        <div class="u-sub">
          {{ userStore.user?.phone || userStore.user?.username }}
        </div>
      </div>
    </div>

    <van-cell-group inset style="margin-top: -18px">
      <van-cell title="账户管理" icon="wallet-o" is-link @click="router.push('/account')" />
      <van-cell title="账本管理" icon="notes-o" is-link @click="router.push('/book')" />
      <van-cell title="分类管理" icon="apps-o" is-link @click="router.push('/category')" />
    </van-cell-group>

    <van-cell-group inset style="margin-top: 12px">
      <van-cell title="导出账单 (CSV)" icon="down" is-link @click="quickExport('csv')" />
      <van-cell title="导出账单 (Excel .xlsx)" icon="description" is-link @click="quickExport('xlsx')" />
    </van-cell-group>

    <van-cell-group inset style="margin-top: 12px">
      <van-cell title="编辑资料" icon="edit" is-link @click="openProfile" />
      <van-cell :title="userStore.user?.hasPassword ? '修改密码' : '设置登录密码'" icon="lock" is-link @click="openPwd" />
      <van-cell title="隐私隐藏金额" icon="eye-o">
        <template #right-icon>
          <van-switch :model-value="userStore.hideAmounts" size="20" @change="userStore.toggleHideAmounts()" />
        </template>
      </van-cell>
    </van-cell-group>

    <div style="padding: 20px 16px">
      <van-button block round plain type="danger" @click="handleLogout">退出登录</van-button>
    </div>

    <van-popup v-model:show="showProfile" round position="bottom" :style="{ padding: '16px 16px 28px' }">
      <div style="text-align: center; font-weight: 600; margin-bottom: 10px">编辑个人资料</div>
      <van-field v-model="profileForm.nickname" label="昵称" maxlength="64" />
      <van-field v-model="profileForm.email" label="邮箱" placeholder="选填" />
      <van-button block round type="primary" color="#1E4E79" style="margin-top: 14px" @click="saveProfile">保存</van-button>
    </van-popup>

    <van-popup v-model:show="showPwd" round position="bottom" :style="{ padding: '16px 16px 28px' }">
      <div style="text-align: center; font-weight: 600; margin-bottom: 10px">
        {{ userStore.user?.hasPassword ? '修改密码' : '设置登录密码' }}
      </div>
      <van-field
        v-if="userStore.user?.hasPassword"
        v-model="pwdForm.oldPassword"
        type="password"
        label="原密码"
        placeholder="请输入原密码"
      />
      <van-field v-model="pwdForm.newPassword" type="password" label="新密码" placeholder="6~64位新密码" />
      <van-button block round type="primary" color="#1E4E79" style="margin-top: 14px" @click="savePwd">确认保存</van-button>
    </van-popup>
  </div>
</template>

<style scoped>
.user-hero {
  background: linear-gradient(150deg, #1E4E79, #2563EB);
  color: #fff;
  padding: 36px 20px 44px;
  display: flex;
  align-items: center;
  gap: 14px;
}
.avatar {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: var(--cn-gold);
  color: #fff;
  font-size: 24px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.u-name { font-size: 19px; font-weight: 700; }
.u-sub { font-size: 13px; opacity: 0.85; margin-top: 2px; }
</style>
