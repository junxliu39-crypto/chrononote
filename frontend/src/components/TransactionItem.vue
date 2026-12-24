<script setup lang="ts">
import { computed } from 'vue'
import { TX_TYPE_LABELS, type TransactionVO } from '@/types/domain'
import { formatTime } from '@/utils/date'
import PrivacyAmount from './PrivacyAmount.vue'

const props = defineProps<{
  item: TransactionVO
  showCopy?: boolean
}>()

const emit = defineEmits<{
  (e: 'click'): void
  (e: 'copy'): void
}>()

const title = computed(() => {
  if (props.item.transactionType === 'TRANSFER') {
    return `${props.item.fromAccountName || '转出'} → ${props.item.toAccountName || '转入'}`
  }
  return props.item.categoryName || TX_TYPE_LABELS[props.item.transactionType]
})

const subtitle = computed(() => {
  const parts: string[] = [formatTime(props.item.transactionDate)]
  if (props.item.transactionType !== 'TRANSFER' && props.item.accountName) parts.push(props.item.accountName)
  if (props.item.merchant) parts.push(props.item.merchant)
  if (props.item.remark) parts.push(props.item.remark)
  return parts.filter(Boolean).join(' · ')
})

const symbolBadge = computed(() => {
  if (props.item.transactionType === 'INCOME') return { text: '收入', sym: '+', cls: 'income' }
  if (props.item.transactionType === 'EXPENSE') return { text: '支出', sym: '-', cls: 'expense' }
  return { text: '转账', sym: '⇄', cls: 'transfer' }
})
</script>

<template>
  <div class="tx-row" @click="emit('click')">
    <div class="tx-icon" :style="{ background: item.categoryColor || (item.transactionType === 'TRANSFER' ? '#2563EB' : '#6B7280') }">
      <van-icon
        :name="item.transactionType === 'TRANSFER' ? 'exchange' : (item.categoryIcon || 'label-o')"
        size="18"
        color="#fff"
      />
    </div>
    <div class="tx-main">
      <div class="tx-title-line">
        <span class="tx-title">{{ title }}</span>
        <span class="tx-badge" :class="symbolBadge.cls">{{ symbolBadge.text }}</span>
        <span v-if="item.status !== 'ACTIVE'" class="tx-status">{{ item.status === 'REVERSED' ? '已撤销' : '已删除' }}</span>
      </div>
      <div class="tx-sub">{{ subtitle }}</div>
    </div>
    <div class="tx-right">
      <div class="tx-amount" :class="`cn-amount-${symbolBadge.cls}`">
        <span v-if="item.transactionType === 'TRANSFER'">⇄ </span>
        <PrivacyAmount :value="item.amount" :signed="true" :type="item.transactionType" />
      </div>
      <button v-if="showCopy" type="button" class="copy-btn" @click.stop="emit('copy')">复制</button>
    </div>
  </div>
</template>

<style scoped>
.tx-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 0;
  border-bottom: 1px solid #F3F4F6;
  cursor: pointer;
}
.tx-row:last-child {
  border-bottom: 0;
}
.tx-icon {
  width: 38px;
  height: 38px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.tx-main {
  flex: 1;
  min-width: 0;
}
.tx-title-line {
  display: flex;
  align-items: center;
  gap: 5px;
}
.tx-title {
  font-size: 14px;
  font-weight: 600;
  color: #111827;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tx-badge {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 4px;
  flex-shrink: 0;
}
.tx-badge.income { background: var(--cn-income-soft); color: var(--cn-income); }
.tx-badge.expense { background: var(--cn-expense-soft); color: var(--cn-expense); }
.tx-badge.transfer { background: var(--cn-transfer-soft); color: var(--cn-transfer); }
.tx-status {
  font-size: 10px;
  padding: 1px 4px;
  border-radius: 4px;
  background: #F3F4F6;
  color: #6B7280;
}
.tx-sub {
  font-size: 11px;
  color: #6B7280;
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tx-right {
  text-align: right;
  flex-shrink: 0;
}
.tx-amount {
  font-size: 15px;
  font-weight: 700;
}
.copy-btn {
  border: 0;
  background: #F3F4F6;
  color: #4B5563;
  font-size: 10px;
  padding: 2px 6px;
  border-radius: 4px;
  margin-top: 2px;
  cursor: pointer;
}
</style>
