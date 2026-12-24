<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'
import { useBookStore } from '@/stores/book'
import { useAccountStore } from '@/stores/account'
import { useCategoryStore } from '@/stores/category'
import { transactionApi } from '@/api/transaction'
import { exportApi } from '@/api/export'
import { formatShortDate } from '@/utils/date'
import type { TransactionType, TransactionVO } from '@/types/domain'
import TransactionItem from '@/components/TransactionItem.vue'

const route = useRoute()
const router = useRouter()
const bookStore = useBookStore()
const accountStore = useAccountStore()
const categoryStore = useCategoryStore()

const records = ref<TransactionVO[]>([])
const loading = ref(false)
const finished = ref(false)
const pageNum = ref(1)
const pageSize = 20
const total = ref(0)

const showFilter = ref(false)
const showExportSheet = ref(false)

const filter = reactive({
  keyword: '',
  type: '' as TransactionType | '',
  categoryId: undefined as number | undefined,
  accountId: undefined as number | undefined,
  startDate: (route.query.startDate as string) || '',
  endDate: (route.query.endDate as string) || '',
  minAmount: '',
  maxAmount: '',
  includeReversed: false
})

const grouped = computed(() => {
  const map = new Map<string, TransactionVO[]>()
  for (const tx of records.value) {
    const k = tx.transactionDate.slice(0, 10)
    if (!map.has(k)) map.set(k, [])
    map.get(k)!.push(tx)
  }
  return Array.from(map.entries()).map(([dateKey, items]) => ({
    dateKey,
    label: formatShortDate(`${dateKey} 00:00:00`),
    items
  }))
})

const flatCategories = computed(() => [...categoryStore.expenseTree, ...categoryStore.incomeTree])

const exportActions = [
  { name: '导出 CSV（Excel 兼容 UTF-8）', value: 'csv' },
  { name: '导出 Excel (.xlsx)', value: 'xlsx' }
]

let reqSeq = 0

async function fetchPage(reset = false) {
  const bookId = bookStore.activeBook?.id
  if (!bookId) return
  const seq = ++reqSeq
  if (reset) {
    pageNum.value = 1
    records.value = []
    finished.value = false
  }
  loading.value = true
  try {
    const res = await transactionApi.list({
      bookId,
      startDate: filter.startDate || undefined,
      endDate: filter.endDate || undefined,
      type: filter.type || undefined,
      categoryId: filter.categoryId,
      accountId: filter.accountId,
      minAmount: filter.minAmount || undefined,
      maxAmount: filter.maxAmount || undefined,
      keyword: filter.keyword.trim() || undefined,
      includeReversed: filter.includeReversed,
      pageNum: pageNum.value,
      pageSize
    })
    if (seq !== reqSeq) return
    total.value = res.total
    records.value = reset ? res.records : [...records.value, ...res.records]
    if (records.value.length >= res.total || res.records.length < pageSize) {
      finished.value = true
    } else {
      pageNum.value += 1
    }
  } catch (err: any) {
    if (seq !== reqSeq) return
    showFailToast(err.message || '加载账单失败')
    finished.value = true
  } finally {
    if (seq === reqSeq) loading.value = false
  }
}

function resetFilter() {
  filter.type = ''
  filter.categoryId = undefined
  filter.accountId = undefined
  filter.startDate = ''
  filter.endDate = ''
  filter.minAmount = ''
  filter.maxAmount = ''
  filter.includeReversed = false
  showFilter.value = false
  fetchPage(true)
}

function applyFilter() {
  showFilter.value = false
  fetchPage(true)
}

async function onExportSelect(action: { value: 'csv' | 'xlsx' }) {
  showExportSheet.value = false
  const bookId = bookStore.activeBook?.id
  if (!bookId) return
  try {
    await exportApi.downloadTransactions(
      {
        bookId,
        startDate: filter.startDate || undefined,
        endDate: filter.endDate || undefined,
        type: filter.type || undefined,
        categoryId: filter.categoryId,
        accountId: filter.accountId,
        minAmount: filter.minAmount || undefined,
        maxAmount: filter.maxAmount || undefined,
        keyword: filter.keyword.trim() || undefined,
        includeReversed: filter.includeReversed
      },
      action.value
    )
    showSuccessToast(`已导出 ${action.value.toUpperCase()} 文件`)
  } catch (err: any) {
    showFailToast(err.message || '导出失败')
  }
}

onMounted(async () => {
  if (!bookStore.books.length) await bookStore.fetchBooks()
  const bookId = bookStore.activeBook?.id
  if (!bookId) return
  if (route.query.categoryId) filter.categoryId = Number(route.query.categoryId)
  if (route.query.accountId) filter.accountId = Number(route.query.accountId)
  await Promise.all([
    accountStore.fetchAccounts(bookId, true),
    categoryStore.fetchCategories(bookId, true)
  ])
  await fetchPage(true)
})
</script>

<template>
  <div class="cn-page cn-page-with-tabbar">
    <van-nav-bar title="账单明细">
      <template #right>
        <van-icon name="down" size="18" style="margin-right: 14px" @click="showExportSheet = true" />
        <van-icon name="filter-o" size="18" @click="showFilter = true" />
      </template>
    </van-nav-bar>

    <van-search
      v-model="filter.keyword"
      placeholder="搜索商户、备注或交易编号"
      show-action
      @search="fetchPage(true)"
      @clear="fetchPage(true)"
    >
      <template #action>
        <span style="color: var(--cn-primary); font-weight: 600" @click="fetchPage(true)">搜索</span>
      </template>
    </van-search>

    <div class="bill-summary">共 {{ total }} 笔记录</div>

    <van-list
      v-model:loading="loading"
      :finished="finished"
      :immediate-check="false"
      finished-text="没有更多账单了"
      @load="fetchPage(false)"
    >
      <div class="bill-content">
        <van-empty v-if="!loading && !grouped.length" description="暂无符合条件的账单" />
        <div v-for="group in grouped" :key="group.dateKey" class="cn-card group-card">
          <div class="group-label">{{ group.label }}</div>
          <TransactionItem
            v-for="tx in group.items"
            :key="tx.id"
            :item="tx"
            show-copy
            @click="router.push(`/bill/detail/${tx.id}`)"
            @copy="router.push({ path: '/transaction/add', query: { copyId: tx.id } })"
          />
        </div>
      </div>
    </van-list>

    <van-popup v-model:show="showFilter" round position="bottom" :style="{ maxHeight: '80vh', padding: '16px' }">
      <div class="filter-title">组合筛选</div>
      <div class="filter-label">交易类型</div>
      <div class="chip-group">
        <button
          v-for="opt in [{ v: '', l: '全部' }, { v: 'EXPENSE', l: '支出' }, { v: 'INCOME', l: '收入' }, { v: 'TRANSFER', l: '转账' }]"
          :key="opt.v"
          type="button"
          class="f-chip"
          :class="{ active: filter.type === opt.v }"
          @click="filter.type = opt.v as TransactionType | ''"
        >
          {{ opt.l }}
        </button>
      </div>

      <van-field v-model="filter.startDate" type="date" label="开始日期" />
      <van-field v-model="filter.endDate" type="date" label="结束日期" />
      <van-field v-model="filter.minAmount" type="number" label="最小金额" placeholder="0.00" />
      <van-field v-model="filter.maxAmount" type="number" label="最大金额" placeholder="不限" />

      <div class="filter-label">分类</div>
      <div class="chip-group">
        <button type="button" class="f-chip" :class="{ active: !filter.categoryId }" @click="filter.categoryId = undefined">全部</button>
        <button
          v-for="c in flatCategories"
          :key="c.id"
          type="button"
          class="f-chip"
          :class="{ active: filter.categoryId === c.id }"
          @click="filter.categoryId = c.id"
        >
          {{ c.categoryName }}
        </button>
      </div>

      <div class="filter-label">账户</div>
      <div class="chip-group">
        <button type="button" class="f-chip" :class="{ active: !filter.accountId }" @click="filter.accountId = undefined">全部</button>
        <button
          v-for="a in accountStore.accounts"
          :key="a.id"
          type="button"
          class="f-chip"
          :class="{ active: filter.accountId === a.id }"
          @click="filter.accountId = a.id"
        >
          {{ a.accountName }}
        </button>
      </div>

      <van-cell title="包含已撤销记录">
        <template #right-icon>
          <van-switch v-model="filter.includeReversed" size="20" />
        </template>
      </van-cell>

      <div class="filter-actions">
        <van-button block round plain @click="resetFilter">重置</van-button>
        <van-button block round type="primary" color="#1E4E79" @click="applyFilter">应用筛选</van-button>
      </div>
    </van-popup>

    <van-action-sheet
      v-model:show="showExportSheet"
      :actions="exportActions"
      cancel-text="取消"
      @select="onExportSelect"
    />
  </div>
</template>

<style scoped>
.bill-summary {
  padding: 6px 16px;
  font-size: 12px;
  color: #6B7280;
}
.bill-content {
  padding: 0 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.group-card {
  padding: 10px 14px;
}
.group-label {
  font-size: 12px;
  font-weight: 600;
  color: #6B7280;
  margin-bottom: 4px;
}
.filter-title {
  text-align: center;
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 10px;
}
.filter-label {
  font-size: 12px;
  color: #6B7280;
  margin: 10px 0 6px;
}
.chip-group {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.f-chip {
  border: 1px solid #E5E7EB;
  background: #F9FAFB;
  color: #374151;
  border-radius: 999px;
  padding: 4px 10px;
  font-size: 12px;
  cursor: pointer;
}
.f-chip.active {
  border-color: var(--cn-primary);
  background: var(--cn-primary);
  color: #fff;
}
.filter-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin-top: 14px;
}
</style>
