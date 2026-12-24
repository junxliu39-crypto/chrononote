<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showDialog, showFailToast, showSuccessToast } from 'vant'
import { useBookStore } from '@/stores/book'
import { useAccountStore } from '@/stores/account'
import { accountApi } from '@/api/account'
import { createIdempotencyKey } from '@/utils/idempotency'
import { LEDGER_TYPE_LABELS, type AccountLedgerVO } from '@/types/domain'
import PrivacyAmount from '@/components/PrivacyAmount.vue'

const route = useRoute()
const router = useRouter()
const bookStore = useBookStore()
const accountStore = useAccountStore()

const accountId = computed(() => {
  const n = Number(route.params.id)
  return Number.isInteger(n) && n > 0 ? n : null
})
const account = computed(() => accountId.value ? accountStore.accounts.find((a) => a.id === accountId.value) || null : null)

const ledgers = ref<AccountLedgerVO[]>([])
const loading = ref(false)
const finished = ref(false)
const pageNum = ref(1)

const showAdjust = ref(false)
const actualBalance = ref('')
const adjustReason = ref('')
const adjusting = ref(false)
const idemKey = ref(createIdempotencyKey())

let reqSeq = 0

async function loadLedgers(reset = false) {
  if (!accountId.value) {
    finished.value = true
    return
  }
  const seq = ++reqSeq
  if (reset) {
    pageNum.value = 1
    ledgers.value = []
    finished.value = false
  }
  loading.value = true
  try {
    const res = await accountApi.ledgers(accountId.value, pageNum.value, 20)
    if (seq !== reqSeq) return
    ledgers.value = reset ? res.records : [...ledgers.value, ...res.records]
    if (ledgers.value.length >= res.total || res.records.length < 20) {
      finished.value = true
    } else {
      pageNum.value += 1
    }
  } catch (err: any) {
    if (seq !== reqSeq) return
    showFailToast(err.message || '加载流水失败')
    finished.value = true
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

async function handleReconcile() {
  if (!accountId.value) return
  try {
    const res = await accountApi.reconcile(accountId.value)
    await showDialog({
      title: res.consistent ? '核对一致' : '发现差异',
      message: `账户快照余额：¥${res.snapshotBalance}\n流水重算余额：¥${res.ledgerCalculatedBalance}\n差异金额：¥${res.diff}`
    })
  } catch (err: any) {
    showFailToast(err.message || '核对失败')
  }
}

function openAdjust() {
  actualBalance.value = account.value?.currentBalance || '0.00'
  adjustReason.value = ''
  idemKey.value = createIdempotencyKey()
  showAdjust.value = true
}

async function submitAdjust() {
  if (!accountId.value) return
  if (actualBalance.value === '' || Number.isNaN(Number(actualBalance.value))) {
    showFailToast('请输入有效金额')
    return
  }
  adjusting.value = true
  try {
    await accountApi.adjust(accountId.value, {
      actualBalance: actualBalance.value,
      reason: adjustReason.value.trim() || '余额盘点调整'
    }, idemKey.value)
    showSuccessToast('余额调整完成')
    showAdjust.value = false
    if (bookStore.activeBook) await accountStore.fetchAccounts(bookStore.activeBook.id, true).catch(() => {})
    await loadLedgers(true).catch(() => {})
  } catch (err: any) {
    showFailToast(err.message || '调整失败')
  } finally {
    adjusting.value = false
  }
}

onMounted(async () => {
  if (!accountId.value) {
    showFailToast('无效的账户 ID')
    router.back()
    return
  }
  try {
    if (!bookStore.books.length) await bookStore.fetchBooks()
    if (bookStore.activeBook) await accountStore.fetchAccounts(bookStore.activeBook.id, true)
  } catch (err: any) {
    showFailToast(err.message || '加载账户失败')
  }
  await loadLedgers(true)
})
</script>

<template>
  <div class="cn-page">
    <van-nav-bar :title="account?.accountName || '账户详情'" left-arrow @click-left="router.back()" />

    <div class="detail-body">
      <div class="cn-card hero">
        <div class="cn-muted">当前余额</div>
        <div class="hero-val" :class="{ neg: Number(account?.currentBalance || 0) < 0 }">
          <PrivacyAmount :value="account?.currentBalance || '0.00'" prefix="¥" />
        </div>
        <div class="hero-btns">
          <van-button size="small" round plain type="primary" @click="openAdjust">余额调整</van-button>
          <van-button size="small" round plain type="success" @click="handleReconcile">一键核对</van-button>
        </div>
      </div>

      <div class="cn-card" style="margin-top: 12px">
        <div class="cn-section-title">资金流水（只追加不可篡改）</div>
        <van-list v-model:loading="loading" :finished="finished" :immediate-check="false" finished-text="没有更多流水了" @load="loadLedgers(false)">
          <van-empty v-if="!loading && !ledgers.length" description="暂无流水记录" image-size="56" />
          <div v-for="l in ledgers" :key="l.id" class="ledger-row">
            <div>
              <div class="l-title">{{ LEDGER_TYPE_LABELS[l.ledgerType] }}</div>
              <div class="cn-muted">{{ l.remark || '-' }} · {{ l.createdAt }}</div>
            </div>
            <div style="text-align: right">
              <div class="l-amt" :class="l.direction === 'IN' ? 'cn-amount-income' : 'cn-amount-expense'">
                {{ l.direction === 'IN' ? '+' : '-' }}<PrivacyAmount :value="l.amount" />
              </div>
              <div class="cn-muted">余额 ¥<PrivacyAmount :value="l.balanceAfter" /></div>
            </div>
          </div>
        </van-list>
      </div>
    </div>

    <van-popup v-model:show="showAdjust" round position="bottom" :style="{ padding: '16px 16px 28px' }">
      <div style="text-align: center; font-weight: 600; margin-bottom: 10px">余额调整</div>
      <van-field v-model="actualBalance" type="number" label="实际余额" placeholder="请输入核对后的实际余额" />
      <van-field v-model="adjustReason" label="调整原因" placeholder="如：盘点差异" />
      <van-button block round type="primary" color="#1E4E79" style="margin-top: 14px" :loading="adjusting" @click="submitAdjust">
        确认调整
      </van-button>
    </van-popup>
  </div>
</template>

<style scoped>
.detail-body { padding: 12px; }
.hero { text-align: center; padding: 20px; }
.hero-val { font-size: 30px; font-weight: 700; margin: 6px 0 14px; }
.hero-val.neg { color: var(--cn-expense); }
.hero-btns { display: flex; justify-content: center; gap: 12px; }
.ledger-row { display: flex; justify-content: space-between; align-items: center; padding: 10px 0; border-bottom: 1px solid #F3F4F6; }
.ledger-row:last-child { border-bottom: 0; }
.l-title { font-size: 14px; font-weight: 600; }
.l-amt { font-size: 15px; font-weight: 700; }
</style>
