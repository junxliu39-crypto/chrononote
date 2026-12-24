<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showFailToast, showSuccessToast, showToast } from 'vant'
import { useBookStore } from '@/stores/book'
import { useAccountStore } from '@/stores/account'
import { useUserStore } from '@/stores/user'
import { accountApi } from '@/api/account'
import { ACCOUNT_TYPE_LABELS, type AccountType, type AccountVO } from '@/types/domain'
import PrivacyAmount from '@/components/PrivacyAmount.vue'

const router = useRouter()
const bookStore = useBookStore()
const accountStore = useAccountStore()
const userStore = useUserStore()

const includeHidden = ref(false)
const showForm = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  accountName: '',
  accountType: 'CASH' as AccountType,
  initialBalance: '0.00',
  isDefault: false,
  isHidden: false
})

async function load() {
  if (!bookStore.books.length) await bookStore.fetchBooks()
  if (!bookStore.activeBook) return
  await accountStore.fetchAccounts(bookStore.activeBook.id, includeHidden.value)
}

function openCreate() {
  editingId.value = null
  form.accountName = ''
  form.accountType = 'BANK'
  form.initialBalance = '0.00'
  form.isDefault = false
  form.isHidden = false
  showForm.value = true
}

function openEdit(acc: AccountVO) {
  editingId.value = acc.id
  form.accountName = acc.accountName
  form.accountType = acc.accountType
  form.initialBalance = acc.initialBalance
  form.isDefault = acc.isDefault === 1
  form.isHidden = acc.isHidden === 1
  showForm.value = true
}

async function save() {
  if (!form.accountName.trim()) {
    showToast('请输入账户名称')
    return
  }
  const bookId = bookStore.activeBook?.id
  if (!bookId) return
  try {
    if (editingId.value) {
      await accountApi.update(editingId.value, {
        accountName: form.accountName.trim(),
        accountType: form.accountType,
        isDefault: form.isDefault,
        isHidden: form.isHidden
      })
      showSuccessToast('账户已更新')
    } else {
      await accountApi.create({
        bookId,
        accountName: form.accountName.trim(),
        accountType: form.accountType,
        initialBalance: form.initialBalance || '0.00',
        isDefault: form.isDefault,
        isHidden: form.isHidden
      })
      showSuccessToast('账户已创建')
    }
    showForm.value = false
    await load()
  } catch (err: any) {
    showFailToast(err.message || '保存失败')
  }
}

async function toggleStatus(acc: AccountVO) {
  try {
    await accountApi.updateStatus(acc.id, acc.status === 1 ? 0 : 1)
    showSuccessToast(acc.status === 1 ? '已停用' : '已启用')
    await load()
  } catch (err: any) {
    showFailToast(err.message || '操作失败')
  }
}

onMounted(load)
</script>

<template>
  <div class="cn-page">
    <van-nav-bar title="账户管理" left-arrow @click-left="router.back()">
      <template #right>
        <van-icon name="plus" size="20" @click="openCreate" />
      </template>
    </van-nav-bar>

    <div class="acc-body">
      <div class="cn-card total-card">
        <div class="total-top">
          <span>净资产余额（启用账户）</span>
          <van-icon :name="userStore.hideAmounts ? 'closed-eye' : 'eye-o'" size="18" @click="userStore.toggleHideAmounts()" />
        </div>
        <div class="total-val"><PrivacyAmount :value="accountStore.totalBalance" prefix="¥" /></div>
      </div>

      <van-cell title="显示已隐藏账户">
        <template #right-icon>
          <van-switch v-model="includeHidden" size="20" @change="load" />
        </template>
      </van-cell>

      <div v-for="acc in accountStore.accounts" :key="acc.id" class="cn-card acc-item" @click="router.push(`/account/detail/${acc.id}`)">
        <div class="acc-left">
          <div class="acc-badge" :style="{ background: acc.color || '#1E4E79' }">
            {{ acc.accountName.slice(0, 1) }}
          </div>
          <div>
            <div class="acc-title">
              {{ acc.accountName }}
              <van-tag v-if="acc.isDefault === 1" type="primary" plain>默认</van-tag>
              <van-tag v-if="acc.status === 0" type="default">停用</van-tag>
              <van-tag v-if="Number(acc.currentBalance) < 0" type="danger" plain>负余额</van-tag>
            </div>
            <div class="cn-muted">{{ ACCOUNT_TYPE_LABELS[acc.accountType] }}</div>
          </div>
        </div>
        <div class="acc-right">
          <div class="acc-bal" :class="{ neg: Number(acc.currentBalance) < 0 }">
            <PrivacyAmount :value="acc.currentBalance" prefix="¥" />
          </div>
          <div class="mini-ops" @click.stop>
            <a @click="openEdit(acc)">编辑</a>
            <a @click="toggleStatus(acc)">{{ acc.status === 1 ? '停用' : '启用' }}</a>
          </div>
        </div>
      </div>
    </div>

    <van-popup v-model:show="showForm" round position="bottom" :style="{ padding: '16px 16px 28px' }">
      <div class="pop-title">{{ editingId ? '编辑账户' : '新增账户' }}</div>
      <van-field v-model="form.accountName" label="账户名称" placeholder="例如：招商银行卡" />
      <div class="type-row">
        <button
          v-for="(label, code) in ACCOUNT_TYPE_LABELS"
          :key="code"
          type="button"
          class="t-chip"
          :class="{ active: form.accountType === code }"
          @click="form.accountType = code as AccountType"
        >
          {{ label }}
        </button>
      </div>
      <van-field v-if="!editingId" v-model="form.initialBalance" type="number" label="初始余额" placeholder="0.00" />
      <van-cell title="设为默认账户">
        <template #right-icon><van-switch v-model="form.isDefault" size="20" /></template>
      </van-cell>
      <van-cell title="隐藏账户">
        <template #right-icon><van-switch v-model="form.isHidden" size="20" /></template>
      </van-cell>
      <van-button block round type="primary" color="#1E4E79" style="margin-top: 14px" @click="save">保存</van-button>
    </van-popup>
  </div>
</template>

<style scoped>
.acc-body { padding: 12px; display: flex; flex-direction: column; gap: 10px; }
.total-card { background: linear-gradient(135deg, #1E4E79, #2563EB); color: #fff; }
.total-top { display: flex; justify-content: space-between; font-size: 12px; opacity: 0.9; }
.total-val { font-size: 26px; font-weight: 700; margin-top: 6px; }
.acc-item { display: flex; align-items: center; justify-content: space-between; cursor: pointer; }
.acc-left { display: flex; align-items: center; gap: 10px; }
.acc-badge { width: 38px; height: 38px; border-radius: 12px; color: #fff; font-weight: 700; display: flex; align-items: center; justify-content: center; }
.acc-title { font-size: 14px; font-weight: 600; display: flex; align-items: center; gap: 4px; }
.acc-right { text-align: right; }
.acc-bal { font-size: 15px; font-weight: 700; }
.acc-bal.neg { color: var(--cn-expense); }
.mini-ops { display: flex; gap: 10px; justify-content: flex-end; font-size: 11px; color: var(--cn-primary); margin-top: 4px; }
.pop-title { text-align: center; font-size: 15px; font-weight: 600; margin-bottom: 10px; }
.type-row { display: flex; flex-wrap: wrap; gap: 6px; padding: 8px 14px; }
.t-chip { border: 1px solid #E5E7EB; background: #F9FAFB; border-radius: 999px; padding: 4px 10px; font-size: 12px; cursor: pointer; }
.t-chip.active { border-color: var(--cn-primary); background: var(--cn-primary); color: #fff; }
</style>
