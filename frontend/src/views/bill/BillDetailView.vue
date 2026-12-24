<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showFailToast, showSuccessToast } from 'vant'
import { transactionApi } from '@/api/transaction'
import { TX_TYPE_LABELS, type TransactionDetailVO } from '@/types/domain'
import PrivacyAmount from '@/components/PrivacyAmount.vue'

const route = useRoute()
const router = useRouter()
const detail = ref<TransactionDetailVO | null>(null)
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    detail.value = await transactionApi.detail(Number(route.params.id))
  } catch (err: any) {
    showFailToast(err.message || '加载失败')
  } finally {
    loading.value = false
  }
}

async function handleDelete() {
  if (!detail.value) return
  try {
    await showConfirmDialog({
      title: '确认删除这笔交易？',
      message: '删除后系统将生成冲正流水恢复账户余额，并保留审计记录。'
    })
    await transactionApi.remove(detail.value.transaction.id)
    showSuccessToast('已删除并冲正')
    router.back()
  } catch (err: any) {
    if (err === 'cancel') return
    showFailToast(err?.message || '删除失败')
  }
}

onMounted(load)
</script>

<template>
  <div class="cn-page detail-page">
    <van-nav-bar title="账单详情" left-arrow @click-left="router.back()" />

    <van-loading v-if="loading" style="text-align: center; padding: 48px 0" />

    <div v-else-if="detail" class="detail-body">
      <div class="cn-card hero">
        <div class="type-tag">{{ TX_TYPE_LABELS[detail.transaction.transactionType] }}</div>
        <div class="big-amt" :class="`cn-amount-${detail.transaction.transactionType.toLowerCase()}`">
          <span v-if="detail.transaction.transactionType === 'TRANSFER'">⇄ </span>
          <PrivacyAmount
            :value="detail.transaction.amount"
            :signed="true"
            :type="detail.transaction.transactionType"
            prefix="¥"
          />
        </div>
        <div class="cn-muted">
          状态：{{ detail.transaction.status === 'ACTIVE' ? '有效' : (detail.transaction.status === 'REVERSED' ? '已撤销' : '已删除') }}
        </div>
      </div>

      <van-cell-group inset style="margin: 12px 0 0">
        <van-cell title="交易编号" :value="detail.transaction.transactionNo" />
        <van-cell
          v-if="detail.transaction.transactionType !== 'TRANSFER'"
          title="分类"
          :value="detail.transaction.categoryName || '-'"
        />
        <van-cell
          v-if="detail.transaction.transactionType === 'TRANSFER'"
          title="转账路径"
          :value="`${detail.transaction.fromAccountName} → ${detail.transaction.toAccountName}`"
        />
        <van-cell v-else title="资金账户" :value="detail.transaction.accountName || '-'" />
        <van-cell title="交易日期" :value="detail.transaction.transactionDate" />
        <van-cell v-if="detail.transaction.merchant" title="商户" :value="detail.transaction.merchant" />
        <van-cell title="备注" :value="detail.transaction.remark || '无'" />
      </van-cell-group>

      <div v-if="detail.operationLogs.length" class="cn-card" style="margin-top: 12px">
        <div class="cn-section-title">操作审计记录</div>
        <div v-for="log in detail.operationLogs" :key="log.id" class="audit-row">
          <div class="audit-action">{{ log.action }} · {{ log.reason || '' }}</div>
          <div class="cn-muted">{{ log.createdAt }}</div>
        </div>
      </div>

      <div v-if="detail.transaction.status === 'ACTIVE'" class="action-bar">
        <van-button block round plain type="primary" @click="router.push(`/transaction/edit/${detail.transaction.id}`)">
          编辑
        </van-button>
        <van-button block round plain @click="router.push({ path: '/transaction/add', query: { copyId: detail.transaction.id } })">
          复制记账
        </van-button>
        <van-button block round plain type="danger" @click="handleDelete">
          删除
        </van-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.detail-body {
  padding: 12px 14px 32px;
}
.hero {
  text-align: center;
  padding: 24px 16px;
}
.type-tag {
  font-size: 13px;
  color: #6B7280;
}
.big-amt {
  font-size: 32px;
  font-weight: 700;
  margin: 8px 0;
}
.audit-row {
  padding: 8px 0;
  border-bottom: 1px solid #F3F4F6;
}
.audit-row:last-child {
  border-bottom: 0;
}
.audit-action {
  font-size: 13px;
  font-weight: 500;
}
.action-bar {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-top: 18px;
}
</style>
