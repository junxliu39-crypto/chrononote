<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showFailToast, showToast } from 'vant'
import dayjs from 'dayjs'
import * as echarts from 'echarts'
import { useBookStore } from '@/stores/book'
import { statisticsApi } from '@/api/statistics'
import type { CategoryStatsVO, OverviewStatsVO, TrendStatsVO } from '@/types/domain'
import PrivacyAmount from '@/components/PrivacyAmount.vue'

const router = useRouter()
const bookStore = useBookStore()

const periodMode = ref<'DAY' | 'MONTH' | 'YEAR' | 'CUSTOM'>('MONTH')
const anchorDate = ref(dayjs().format('YYYY-MM-DD'))
const customStart = ref(dayjs().startOf('month').format('YYYY-MM-DD'))
const customEnd = ref(dayjs().endOf('month').format('YYYY-MM-DD'))
const catType = ref<'EXPENSE' | 'INCOME'>('EXPENSE')

const overview = ref<OverviewStatsVO>({ totalIncome: '0.00', totalExpense: '0.00', balance: '0.00', savingsRate: null, transactionCount: 0 })
const catStats = ref<CategoryStatsVO>({ totalAmount: '0.00', items: [] })
const trendStats = ref<TrendStatsVO>({ granularity: 'DAY', points: [] })

const pieRef = ref<HTMLElement | null>(null)
const trendRef = ref<HTMLElement | null>(null)
let pieChart: echarts.ECharts | null = null
let trendChart: echarts.ECharts | null = null

const range = computed(() => {
  const d = dayjs(anchorDate.value)
  if (periodMode.value === 'DAY') {
    return { startDate: d.format('YYYY-MM-DD'), endDate: d.format('YYYY-MM-DD'), label: d.format('YYYY年MM月DD日'), gran: 'DAY' as const }
  }
  if (periodMode.value === 'MONTH') {
    return { startDate: d.startOf('month').format('YYYY-MM-DD'), endDate: d.endOf('month').format('YYYY-MM-DD'), label: d.format('YYYY年MM月'), gran: 'DAY' as const }
  }
  if (periodMode.value === 'YEAR') {
    return { startDate: d.startOf('year').format('YYYY-MM-DD'), endDate: d.endOf('year').format('YYYY-MM-DD'), label: d.format('YYYY年'), gran: 'MONTH' as const }
  }
  const days = dayjs(customEnd.value).diff(dayjs(customStart.value), 'day')
  return { startDate: customStart.value, endDate: customEnd.value, label: `${customStart.value} ~ ${customEnd.value}`, gran: days > 62 ? 'MONTH' as const : 'DAY' as const }
})

function step(delta: number) {
  const d = dayjs(anchorDate.value)
  if (periodMode.value === 'DAY') anchorDate.value = d.add(delta, 'day').format('YYYY-MM-DD')
  else if (periodMode.value === 'MONTH') anchorDate.value = d.add(delta, 'month').format('YYYY-MM-DD')
  else if (periodMode.value === 'YEAR') anchorDate.value = d.add(delta, 'year').format('YYYY-MM-DD')
}

let reqSeq = 0

async function loadAll() {
  const seq = ++reqSeq
  try {
    if (!bookStore.books.length) await bookStore.fetchBooks()
    const bookId = bookStore.activeBook?.id
    if (!bookId || seq !== reqSeq) return
    const r = range.value
    if (!r.startDate || !r.endDate) return
    if (r.endDate < r.startDate) {
      showToast('结束日期不能早于开始日期')
      return
    }
    const [ov, cs, ts] = await Promise.all([
      statisticsApi.overview(bookId, r.startDate, r.endDate),
      statisticsApi.category(bookId, r.startDate, r.endDate, catType.value),
      statisticsApi.trend(bookId, r.startDate, r.endDate, r.gran)
    ])
    if (seq !== reqSeq) return
    overview.value = ov
    catStats.value = cs
    trendStats.value = ts
    await nextTick()
    if (seq === reqSeq) renderCharts()
  } catch (err: any) {
    if (seq !== reqSeq) return
    showFailToast(err.message || '加载统计数据失败')
  }
}

function renderCharts() {
  if (pieRef.value) {
    if (!pieChart) pieChart = echarts.init(pieRef.value)
    const items = catStats.value.items
    pieChart.setOption({
      tooltip: { trigger: 'item', renderMode: 'richText', formatter: '{b}: ¥{c} ({d}%)' },
      series: [
        {
          type: 'pie',
          radius: ['52%', '80%'],
          label: { show: false },
          data: items.length
            ? items.map((i) => ({ name: i.categoryName, value: Number(i.amount), itemStyle: { color: i.color || '#2563EB' } }))
            : [{ name: '暂无数据', value: 1, itemStyle: { color: '#E5E7EB' } }]
        }
      ]
    })
  }
  if (trendRef.value) {
    if (!trendChart) trendChart = echarts.init(trendRef.value)
    const pts = trendStats.value.points
    trendChart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['收入', '支出'], bottom: 0, textStyle: { fontSize: 11 } },
      grid: { left: 42, right: 12, top: 16, bottom: 42 },
      xAxis: {
        type: 'category',
        data: pts.map((p) => (trendStats.value.granularity === 'DAY' ? p.label.slice(5) : p.label.slice(2))),
        axisLabel: { fontSize: 10 }
      },
      yAxis: { type: 'value', axisLabel: { fontSize: 10 } },
      series: [
        { name: '收入', type: 'line', smooth: true, color: '#16A34A', data: pts.map((p) => Number(p.income)) },
        { name: '支出', type: 'bar', color: '#DC2626', barMaxWidth: 14, data: pts.map((p) => Number(p.expense)) }
      ]
    })
  }
}

watch([periodMode, anchorDate, catType], loadAll)
onMounted(loadAll)
onBeforeUnmount(() => {
  pieChart?.dispose()
  trendChart?.dispose()
  pieChart = null
  trendChart = null
})
</script>

<template>
  <div class="cn-page cn-page-with-tabbar">
    <van-nav-bar title="统计分析" />

    <van-tabs v-model:active="periodMode" color="#1E4E79">
      <van-tab title="日" name="DAY" />
      <van-tab title="月" name="MONTH" />
      <van-tab title="年" name="YEAR" />
      <van-tab title="自定义" name="CUSTOM" />
    </van-tabs>

    <div class="stat-body">
      <div v-if="periodMode !== 'CUSTOM'" class="period-bar">
        <van-button size="mini" round icon="arrow-left" @click="step(-1)" />
        <span class="period-label">{{ range.label }}</span>
        <van-button size="mini" round icon="arrow" @click="step(1)" />
      </div>
      <div v-else class="cn-card" style="padding: 6px 12px">
        <van-field v-model="customStart" type="date" label="开始日期" />
        <van-field v-model="customEnd" type="date" label="结束日期" />
        <van-button block round size="small" type="primary" color="#1E4E79" style="margin: 8px 0" @click="loadAll">查询</van-button>
      </div>

      <div class="cn-card overview-card">
        <div class="ov-grid">
          <div>
            <div class="cn-muted">总收入 (+)</div>
            <div class="ov-val cn-amount-income"><PrivacyAmount :value="overview.totalIncome" prefix="¥" /></div>
          </div>
          <div>
            <div class="cn-muted">总支出 (-)</div>
            <div class="ov-val cn-amount-expense"><PrivacyAmount :value="overview.totalExpense" prefix="¥" /></div>
          </div>
          <div>
            <div class="cn-muted">结余</div>
            <div class="ov-val"><PrivacyAmount :value="overview.balance" prefix="¥" /></div>
          </div>
          <div>
            <div class="cn-muted">储蓄率</div>
            <div class="ov-val">{{ overview.savingsRate != null ? `${overview.savingsRate}%` : '不适用' }}</div>
          </div>
        </div>
      </div>

      <div class="cn-card">
        <div class="cn-section-title">
          <span>分类占比排行</span>
          <div class="mini-seg">
            <button type="button" :class="{ active: catType === 'EXPENSE' }" @click="catType = 'EXPENSE'">支出</button>
            <button type="button" :class="{ active: catType === 'INCOME' }" @click="catType = 'INCOME'">收入</button>
          </div>
        </div>
        <div ref="pieRef" class="pie-box" />
        <van-empty v-if="!catStats.items.length" description="该周期暂无数据" image-size="56" />
        <div
          v-for="item in catStats.items"
          :key="item.categoryId"
          class="rank-row"
          @click="router.push({ path: '/bill', query: { categoryId: item.categoryId, startDate: range.startDate, endDate: range.endDate } })"
        >
          <div class="rank-top">
            <span class="rank-dot" :style="{ background: item.color || '#2563EB' }" />
            <span class="rank-name">{{ item.categoryName }} <span class="cn-muted">({{ item.count }}笔)</span></span>
            <span class="rank-amt"><PrivacyAmount :value="item.amount" prefix="¥" /></span>
            <span class="rank-pct">{{ item.percentage }}%</span>
          </div>
          <div class="rank-bar">
            <div class="rank-fill" :style="{ width: `${item.percentage}%`, background: item.color || '#2563EB' }" />
          </div>
        </div>
      </div>

      <div class="cn-card">
        <div class="cn-section-title">
          <span>收支趋势（{{ trendStats.granularity === 'DAY' ? '按日' : '按月' }}）</span>
        </div>
        <div ref="trendRef" class="trend-box" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.stat-body {
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.period-bar {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
}
.period-label {
  font-size: 14px;
  font-weight: 600;
}
.ov-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 12px;
}
.ov-val {
  font-size: 18px;
  font-weight: 700;
  margin-top: 2px;
}
.mini-seg {
  display: inline-flex;
  background: #F3F4F6;
  border-radius: 999px;
  padding: 2px;
}
.mini-seg button {
  border: 0;
  background: transparent;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 12px;
  color: #4B5563;
  cursor: pointer;
}
.mini-seg button.active {
  background: #fff;
  color: var(--cn-primary);
  font-weight: 600;
}
.pie-box {
  width: 100%;
  height: 190px;
}
.trend-box {
  width: 100%;
  height: 220px;
}
.rank-row {
  padding: 8px 0;
  cursor: pointer;
}
.rank-top {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}
.rank-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.rank-name { flex: 1; }
.rank-amt { font-weight: 600; }
.rank-pct {
  width: 48px;
  text-align: right;
  font-size: 12px;
  color: #6B7280;
  font-variant-numeric: tabular-nums;
}
.rank-bar {
  height: 6px;
  background: #F3F4F6;
  border-radius: 999px;
  overflow: hidden;
  margin-top: 4px;
}
.rank-fill {
  height: 100%;
  border-radius: 999px;
}
</style>
