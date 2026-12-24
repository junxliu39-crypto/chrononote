<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast, showToast } from 'vant'
import { useBookStore } from '@/stores/book'
import { useAccountStore } from '@/stores/account'
import { useCategoryStore } from '@/stores/category'
import { transactionApi } from '@/api/transaction'
import { createIdempotencyKey } from '@/utils/idempotency'
import { nowDateTime, todayDate } from '@/utils/date'
import { storage } from '@/utils/storage'
import type { TransactionType } from '@/types/domain'
import AmountInput from '@/components/AmountInput.vue'
import CategoryPicker from '@/components/CategoryPicker.vue'
import AccountPicker from '@/components/AccountPicker.vue'

const route = useRoute()
const router = useRouter()
const bookStore = useBookStore()
const accountStore = useAccountStore()
const categoryStore = useCategoryStore()

const editId = computed(() => (route.params.id ? Number(route.params.id) : null))
const isEdit = computed(() => editId.value !== null && !Number.isNaN(editId.value))
const copyId = computed(() => (route.query.copyId ? Number(route.query.copyId) : null))

const txType = ref<TransactionType>(storage.getLastTxType())
const origWasTransfer = ref(false)
const amountStr = ref('0')
const categoryId = ref<number | null>(null)
const accountId = ref<number | null>(null)
const fromAccountId = ref<number | null>(null)
const toAccountId = ref<number | null>(null)
const dateStr = ref(todayDate())
const timeStr = ref(nowDateTime().slice(11))
const merchant = ref('')
const remark = ref('')
const submitting = ref(false)
const idemKey = ref(createIdempotencyKey())

const activeCategories = computed(() =>
  txType.value === 'INCOME' ? categoryStore.incomeTree : categoryStore.expenseTree
)

function selectType(next: TransactionType) {
  if (isEdit.value) {
    if (origWasTransfer.value && next !== 'TRANSFER') {
      showToast('转账不支持原地切换为收支，请删除后重记')
      return
    }
    if (!origWasTransfer.value && next === 'TRANSFER') {
      showToast('收支不支持原地切换为转账，请删除后重记')
      return
    }
  }
  txType.value = next
  if (next !== 'TRANSFER') {
    const list = next === 'INCOME' ? categoryStore.incomeTree : categoryStore.expenseTree
    categoryId.value = list[0]?.id || null
  }
}

async function ensureBootstrap() {
  if (!bookStore.books.length) await bookStore.fetchBooks()
  const bookId = bookStore.activeBook?.id
  if (!bookId) return
  await Promise.all([
    accountStore.fetchAccounts(bookId, false),
    categoryStore.fetchCategories(bookId, false)
  ])
  const defaultAcc = accountStore.defaultAccount
  accountId.value = defaultAcc?.id || null
  fromAccountId.value = defaultAcc?.id || null
  toAccountId.value = accountStore.activeAccounts.find((a) => a.id !== defaultAcc?.id)?.id || defaultAcc?.id || null
}

function normalizeAmountForInput(raw: string | number): string {
  const s = String(raw).trim()
  if (!s || !/^\d+(\.\d+)?$/.test(s)) return '0'
  const [intPart, decPart] = s.split('.')
  const cleanInt = intPart.replace(/^0+(?=\d)/, '') || '0'
  if (!decPart) return cleanInt
  const cleanDec = decPart.replace(/0+$/, '')
  return cleanDec ? `${cleanInt}.${cleanDec}` : cleanInt
}

async function loadExisting(id: number, asCopy: boolean) {
  const detail = await transactionApi.detail(id)
  const tx = detail.transaction
  txType.value = tx.transactionType
  origWasTransfer.value = !asCopy && tx.transactionType === 'TRANSFER'
  amountStr.value = normalizeAmountForInput(tx.amount)
  categoryId.value = tx.categoryId || null
  accountId.value = tx.accountId || null
  fromAccountId.value = tx.fromAccountId || tx.accountId || null
  toAccountId.value = tx.toAccountId || null
  if (!asCopy) {
    dateStr.value = tx.transactionDate.slice(0, 10)
    timeStr.value = tx.transactionDate.slice(11, 19) || '12:00:00'
  }
  merchant.value = tx.merchant || ''
  remark.value = tx.remark || ''
}

onMounted(async () => {
  await ensureBootstrap()
  if (route.query.type && ['EXPENSE', 'INCOME', 'TRANSFER'].includes(String(route.query.type))) {
    txType.value = String(route.query.type) as TransactionType
  }
  if (isEdit.value && editId.value) {
    try {
      await loadExisting(editId.value, false)
    } catch (err: any) {
      showFailToast(err.message || '加载交易失败')
      router.back()
    }
  } else if (copyId.value) {
    try {
      await loadExisting(copyId.value, true)
    } catch {
      // ignore invalid copyId
    }
  } else if (txType.value !== 'TRANSFER') {
    categoryId.value = activeCategories.value[0]?.id || null
  }
})

async function handleSubmit(continueAfter: boolean) {
  const bookId = bookStore.activeBook?.id
  if (!bookId) return
  const numAmount = Number(amountStr.value)
  if (!Number.isFinite(numAmount) || numAmount <= 0) {
    showToast('请输入大于 0 的金额')
    return
  }
  const txDateTime = `${dateStr.value} ${timeStr.value.length === 8 ? timeStr.value : '12:00:00'}`

  if (txType.value === 'TRANSFER') {
    if (!fromAccountId.value || !toAccountId.value) {
      showToast('请选择转出与转入账户')
      return
    }
    if (fromAccountId.value === toAccountId.value) {
      showToast('转出账户与转入账户不能相同')
      return
    }
  } else {
    if (!categoryId.value) {
      showToast('请选择分类')
      return
    }
    if (!accountId.value) {
      showToast('请选择账户')
      return
    }
  }

  submitting.value = true
  try {
    if (isEdit.value && editId.value) {
      await transactionApi.update(editId.value, {
        transactionType: txType.value,
        categoryId: txType.value === 'TRANSFER' ? undefined : categoryId.value!,
        accountId: txType.value === 'TRANSFER' ? undefined : accountId.value!,
        fromAccountId: txType.value === 'TRANSFER' ? fromAccountId.value! : undefined,
        toAccountId: txType.value === 'TRANSFER' ? toAccountId.value! : undefined,
        amount: amountStr.value,
        transactionDate: txDateTime,
        merchant: txType.value === 'TRANSFER' ? undefined : merchant.value.trim(),
        remark: remark.value.trim()
      })
      showSuccessToast('已保存修改')
      await accountStore.fetchAccounts(bookId, false).catch(() => {})
      router.back()
      return
    }

    if (txType.value === 'TRANSFER') {
      await transactionApi.transfer(
        {
          bookId,
          fromAccountId: fromAccountId.value!,
          toAccountId: toAccountId.value!,
          amount: amountStr.value,
          transactionDate: txDateTime,
          remark: remark.value.trim() || undefined
        },
        idemKey.value
      )
    } else {
      await transactionApi.create(
        {
          bookId,
          transactionType: txType.value,
          categoryId: categoryId.value!,
          accountId: accountId.value!,
          amount: amountStr.value,
          transactionDate: txDateTime,
          merchant: merchant.value.trim() || undefined,
          remark: remark.value.trim() || undefined
        },
        idemKey.value
      )
      storage.pushRecentCategoryId(txType.value, categoryId.value!)
    }

    storage.setLastTxType(txType.value)
    idemKey.value = createIdempotencyKey()
    await accountStore.fetchAccounts(bookId, false).catch(() => {})
    showSuccessToast('记账成功')

    if (continueAfter) {
      amountStr.value = '0'
      merchant.value = ''
      remark.value = ''
      timeStr.value = nowDateTime().slice(11)
    } else {
      router.replace('/home')
    }
  } catch (err: any) {
    showFailToast(err.message || '保存失败')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="tx-form-page">
    <van-nav-bar
      :title="isEdit ? '编辑记账' : '快速记账'"
      left-arrow
      @click-left="router.back()"
    />

    <div class="type-switch">
      <button type="button" class="ts-btn" :class="{ active: txType === 'EXPENSE', exp: txType === 'EXPENSE' }" @click="selectType('EXPENSE')">
        支出 (-)
      </button>
      <button type="button" class="ts-btn" :class="{ active: txType === 'INCOME', inc: txType === 'INCOME' }" @click="selectType('INCOME')">
        收入 (+)
      </button>
      <button type="button" class="ts-btn" :class="{ active: txType === 'TRANSFER', tr: txType === 'TRANSFER' }" @click="selectType('TRANSFER')">
        转账 (⇄)
      </button>
    </div>

    <div class="tx-scroll-body">
      <div v-if="txType !== 'TRANSFER'" class="cn-card" style="padding: 8px 0">
        <CategoryPicker
          v-model="categoryId"
          :categories="activeCategories"
          :type="txType"
        />
      </div>

      <div class="cn-card" style="padding: 4px 0; margin-top: 10px">
        <template v-if="txType === 'TRANSFER'">
          <AccountPicker v-model="fromAccountId" :accounts="accountStore.activeAccounts" label="转出账户" />
          <AccountPicker v-model="toAccountId" :accounts="accountStore.activeAccounts" label="转入账户" />
        </template>
        <template v-else>
          <AccountPicker v-model="accountId" :accounts="accountStore.activeAccounts" label="资金账户" />
        </template>
        <van-field v-model="dateStr" type="date" label="交易日期" />
        <van-field v-if="txType !== 'TRANSFER'" v-model="merchant" label="商户" placeholder="选填，如：星巴克" maxlength="100" />
        <van-field v-model="remark" label="备注" placeholder="选填，记录这笔流光" maxlength="200" />
      </div>
    </div>

    <div class="keypad-dock">
      <AmountInput
        v-model="amountStr"
        :tx-type="txType"
        :submitting="submitting"
        :edit-mode="isEdit"
        @save="handleSubmit(false)"
        @save-continue="handleSubmit(true)"
      />
    </div>
  </div>
</template>

<style scoped>
.tx-form-page {
  min-height: 100vh;
  background: var(--cn-bg);
  display: flex;
  flex-direction: column;
}
.type-switch {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  padding: 10px 14px;
  background: #fff;
  border-bottom: 1px solid #F3F4F6;
}
.ts-btn {
  border: 1px solid #E5E7EB;
  background: #F9FAFB;
  color: #4B5563;
  border-radius: 999px;
  padding: 7px 0;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}
.ts-btn.active.exp { background: var(--cn-expense); border-color: var(--cn-expense); color: #fff; }
.ts-btn.active.inc { background: var(--cn-income); border-color: var(--cn-income); color: #fff; }
.ts-btn.active.tr { background: var(--cn-transfer); border-color: var(--cn-transfer); color: #fff; }
.tx-scroll-body {
  flex: 1;
  padding: 10px 12px 268px;
  overflow-y: auto;
}
.keypad-dock {
  position: fixed;
  bottom: 0;
  left: 50%;
  transform: translateX(-50%);
  width: 100%;
  max-width: 430px;
  z-index: 90;
}
</style>
