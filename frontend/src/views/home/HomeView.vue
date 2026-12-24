<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showFailToast } from 'vant'
import * as echarts from 'echarts'
import { useUserStore } from '@/stores/user'
import { useBookStore } from '@/stores/book'
import { useAccountStore } from '@/stores/account'
import { useCategoryStore } from '@/stores/category'
import { statisticsApi } from '@/api/statistics'
import { transactionApi } from '@/api/transaction'
import { currentMonthRange, formatShortDate, shiftMonth } from '@/utils/date'
import type { CategoryStatsVO, OverviewStatsVO, TransactionVO } from '@/types/domain'
import PrivacyAmount from '@/components/PrivacyAmount.vue'
import TransactionItem from '@/components/TransactionItem.vue'

const router = useRouter()
const userStore = useUserStore()
const bookStore = useBookStore()
const accountStore = useAccountStore()
const categoryStore = useCategoryStore()

const monthStr = ref(currentMonthRange().value)
const showBookSheet = ref(false)
const overview = ref<OverviewStatsVO>({ totalIncome: '0.00', totalExpense: '0.00', balance: '0.00', savingsRate: null, transactionCount: 0 })
const categoryStats = ref<CategoryStatsVO>({ totalAmount: '0.00', items: [] })
const recentTxs = ref<TransactionVO[]>([])
const donutRef = ref<HTMLElement | null>(null)
let chart: echarts.ECharts | null = null

const monthInfo = computed(() => currentMonthRange(monthStr.value))

const groupedRecent = computed(() => {
  const groups = new Map<string, TransactionVO[]>()
  for (const tx of recentTxs.value) {
    const key = tx.transactionDate.slice(0, 10)
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key)!.push(tx)
  }
  return Array.from(groups.entries()).map(([dateKey, items]) => ({
    dateKey,
    label: formatShortDate(`${dateKey} 00:00:00`),
    items
  }))
})

let reqSeq = 0

async function loadData() {
  const seq = ++reqSeq
  try {
    if (!bookStore.books.length) {
      await bookStore.fetchBooks()
    }
    const bookId = bookStore.activeBook?.id
    if (!bookId || seq !== reqSeq) return
    const { startDate, endDate } = monthInfo.value
    const [ov, cat, txPage] = await Promise.all([
      statisticsApi.overview(bookId, startDate, endDate),
      statisticsApi.category(bookId, startDate, endDate, 'EXPENSE'),
      transactionApi.list({ bookId, startDate, endDate, pageNum: 1, pageSize: 10 }),
      accountStore.fetchAccounts(bookId, false),
      categoryStore.fetchCategories(bookId, false)
    ])
    if (seq !== reqSeq) return
    overview.value = ov
    categoryStats.value = cat
    recentTxs.value = txPage.records
    await nextTick()
    if (seq === reqSeq) renderDonut()
  } catch (err: any) {
    if (seq !== reqSeq) return
    showFailToast(err.message || '加载首页数据失败')
  }
}

function renderDonut() {
  if (!donutRef.value) return
  if (!chart) {
    chart = echarts.init(donutRef.value)
  }
  const items = categoryStats.value.items.slice(0, 6)
  chart.setOption({
    tooltip: { trigger: 'item', renderMode: 'richText', formatter: '{b}: ¥{c} ({d}%)' },
    series: [
      {
        type: 'pie',
        radius: ['56%', '84%'],
        avoidLabelOverlap: false,
        label: { show: false },
        data: items.length
          ? items.map((i) => ({ name: i.categoryName, value: Number(i.amount), itemStyle: { color: i.color || '#2563EB' } }))
          : [{ name: '暂无支出', value: 1, itemStyle: { color: '#E5E7EB' } }]
      }
    ]
  })
}

function switchBook(id: number) {
  bookStore.setActiveBook(id)
  showBookSheet.value = false
  loadData()
}

function stepMonth(delta: number) {
  monthStr.value = shiftMonth(monthStr.value, delta)
}

watch(monthStr, () => loadData())

onMounted(async () => {
  if (!userStore.user) {
    await userStore.loadProfile().catch(() => {})
  }
  await loadData()
})

onBeforeUnmount(() => {
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div class="cn-page cn-page-with-tabbar home-page">
    <!-- Top Header -->
    <div class="home-header">
      <div class="header-top">
        <button type="button" class="book-btn" @click="showBookSheet = true">
          <span class="mini-badge">拾</span>
          <span>{{ bookStore.activeBook?.bookName || '我的账本' }}</span>
          <van-icon name="arrow-down" size="12" />
        </button>
        <div class="header-actions">
          <button type="button" class="icon-btn" aria-label="隐藏或显示金额" @click="userStore.toggleHideAmounts()">
            <van-icon :name="userStore.hideAmounts ? 'closed-eye' : 'eye-o'" size="19" color="#fff" />
          </button>
          <button type="button" class="icon-btn" aria-label="搜索账单" @click="router.push('/bill')">
            <van-icon name="search" size="19" color="#fff" />
          </button>
        </div>
      </div>

      <div class="month-bar">
        <button type="button" class="month-step" @click="stepMonth(-1)"><van-icon name="arrow-left" /></button>
        <span class="month-label">{{ monthInfo.label }}</span>
        <button type="button" class="month-step" @click="stepMonth(1)"><van-icon name="arrow" /></button>
      </div>

      <div class="hero-card">
        <div class="hero-balance-label">本月结余</div>
        <div class="hero-balance-val">
          <PrivacyAmount :value="overview.balance" prefix="¥" />
        </div>
        <div class="hero-metrics">
          <div>
            <div class="metric-label">收入 (+)</div>
            <div class="metric-val income"><PrivacyAmount :value="overview.totalIncome" prefix="¥" /></div>
          </div>
          <div>
            <div class="metric-label">支出 (-)</div>
            <div class="metric-val expense"><PrivacyAmount :value="overview.totalExpense" prefix="¥" /></div>
          </div>
          <div>
            <div class="metric-label">储蓄率</div>
            <div class="metric-val">{{ overview.savingsRate != null ? `${overview.savingsRate}%` : '不适用' }}</div>
          </div>
        </div>
      </div>
    </div>

    <div class="home-content">
      <!-- Accounts strip -->
      <div class="cn-card">
        <div class="cn-section-title">
          <span>账户余额 · <PrivacyAmount :value="accountStore.totalBalance" prefix="¥" /></span>
          <a class="link-more" @click="router.push('/account')">管理 <van-icon name="arrow" /></a>
        </div>
        <div class="acc-strip">
          <div
            v-for="acc in accountStore.activeAccounts"
            :key="acc.id"
            class="acc-pill"
            @click="router.push(`/account/detail/${acc.id}`)"
          >
            <div class="acc-pill-name">
              {{ acc.accountName }}
              <span v-if="Number(acc.currentBalance) < 0" class="neg-dot" />
            </div>
            <div class="acc-pill-bal" :class="{ neg: Number(acc.currentBalance) < 0 }">
              <PrivacyAmount :value="acc.currentBalance" prefix="¥" />
            </div>
          </div>
        </div>
      </div>

      <!-- Category donut -->
      <div class="cn-card">
        <div class="cn-section-title">
          <span>支出分类概览</span>
          <a class="link-more" @click="router.push('/statistics')">详情 <van-icon name="arrow" /></a>
        </div>
        <div class="donut-row">
          <div ref="donutRef" class="donut-chart" />
          <div class="donut-legend">
            <div v-if="!categoryStats.items.length" class="cn-muted">本月暂无消费记录</div>
            <div
              v-for="item in categoryStats.items.slice(0, 4)"
              :key="item.categoryId"
              class="legend-item"
              @click="router.push({ path: '/bill', query: { categoryId: item.categoryId, startDate: monthInfo.startDate, endDate: monthInfo.endDate } })"
            >
              <span class="legend-dot" :style="{ background: item.color || '#2563EB' }" />
              <span class="legend-name">{{ item.categoryName }}</span>
              <span class="legend-pct">{{ item.percentage }}%</span>
            </div>
          </div>
        </div>
      </div>

      <!-- Recent bills -->
      <div class="cn-card">
        <div class="cn-section-title">
          <span>近期账单</span>
          <a class="link-more" @click="router.push('/bill')">全部 <van-icon name="arrow" /></a>
        </div>
        <div v-if="!groupedRecent.length" class="empty-tip">
          <van-empty description="还没有账单，点击底部 + 记一笔吧" image-size="68" />
        </div>
        <div v-for="group in groupedRecent" :key="group.dateKey" class="tx-group">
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
    </div>

    <van-popup v-model:show="showBookSheet" round position="bottom" :style="{ padding: '16px' }">
      <div class="sheet-title">切换账本</div>
      <van-cell
        v-for="b in bookStore.books"
        :key="b.id"
        :title="b.bookName"
        :label="b.description || ''"
        is-link
        @click="switchBook(b.id)"
      >
        <template #right-icon>
          <van-icon v-if="b.id === bookStore.activeBook?.id" name="success" color="#1E4E79" />
        </template>
      </van-cell>
      <van-button block round plain type="primary" style="margin-top: 12px" @click="router.push('/book')">
        管理账本
      </van-button>
    </van-popup>
  </div>
</template>

<style scoped>
.home-header {
  background: linear-gradient(160deg, #1E4E79 0%, #2563EB 100%);
  padding: 14px 16px 22px;
  color: #fff;
  border-bottom-left-radius: 22px;
  border-bottom-right-radius: 22px;
}
.header-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.book-btn {
  border: 0;
  background: rgba(255, 255, 255, 0.16);
  color: #fff;
  border-radius: 999px;
  padding: 5px 12px 5px 6px;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}
.mini-badge {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--cn-gold);
  color: #fff;
  font-size: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.header-actions {
  display: flex;
  gap: 6px;
}
.icon-btn {
  border: 0;
  background: rgba(255, 255, 255, 0.14);
  width: 32px;
  height: 32px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.month-bar {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  margin: 14px 0 12px;
}
.month-step {
  border: 0;
  background: rgba(255, 255, 255, 0.14);
  color: #fff;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.month-label {
  font-size: 15px;
  font-weight: 600;
}
.hero-card {
  background: rgba(255, 255, 255, 0.14);
  border-radius: 14px;
  padding: 14px 16px;
  backdrop-filter: blur(6px);
}
.hero-balance-label {
  font-size: 12px;
  opacity: 0.85;
}
.hero-balance-val {
  font-size: 28px;
  font-weight: 700;
  margin: 4px 0 12px;
}
.hero-metrics {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}
.metric-label {
  font-size: 11px;
  opacity: 0.8;
}
.metric-val {
  font-size: 14px;
  font-weight: 600;
  margin-top: 2px;
}
.metric-val.income { color: #BBF7D0; }
.metric-val.expense { color: #FECACA; }
.home-content {
  padding: 14px 14px 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.link-more {
  font-size: 12px;
  color: var(--cn-primary);
  font-weight: 500;
  cursor: pointer;
}
.acc-strip {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding-bottom: 2px;
}
.acc-pill {
  flex: 0 0 auto;
  min-width: 96px;
  background: #F4F6F9;
  border-radius: 10px;
  padding: 8px 10px;
  cursor: pointer;
}
.acc-pill-name {
  font-size: 12px;
  color: #4B5563;
  display: flex;
  align-items: center;
  gap: 4px;
}
.neg-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--cn-expense);
}
.acc-pill-bal {
  font-size: 14px;
  font-weight: 700;
  margin-top: 4px;
}
.acc-pill-bal.neg {
  color: var(--cn-expense);
}
.donut-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.donut-chart {
  width: 116px;
  height: 116px;
  flex-shrink: 0;
}
.donut-legend {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 7px;
}
.legend-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  cursor: pointer;
}
.legend-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.legend-name {
  flex: 1;
}
.legend-pct {
  color: #6B7280;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}
.group-label {
  font-size: 11px;
  color: #6B7280;
  margin: 8px 0 2px;
}
.sheet-title {
  text-align: center;
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 10px;
}
</style>
