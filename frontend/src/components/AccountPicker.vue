<script setup lang="ts">
import { computed, ref } from 'vue'
import { ACCOUNT_TYPE_LABELS, type AccountVO } from '@/types/domain'
import PrivacyAmount from './PrivacyAmount.vue'

const props = defineProps<{
  accounts: AccountVO[]
  modelValue: number | null
  label?: string
  placeholder?: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', id: number): void
}>()

const show = ref(false)
const selected = computed(() => props.accounts.find((a) => a.id === props.modelValue) || null)

function pick(id: number) {
  emit('update:modelValue', id)
  show.value = false
}
</script>

<template>
  <div>
    <van-cell
      :title="label || '账户'"
      :value="selected ? selected.accountName : (placeholder || '请选择账户')"
      is-link
      @click="show = true"
    />
    <van-popup v-model:show="show" round position="bottom" :style="{ maxHeight: '60vh', padding: '16px' }">
      <div class="picker-title">选择{{ label || '账户' }}</div>
      <div class="acc-list">
        <button
          v-for="acc in accounts"
          :key="acc.id"
          type="button"
          class="acc-row"
          :class="{ active: acc.id === modelValue }"
          @click="pick(acc.id)"
        >
          <div class="acc-left">
            <span class="acc-dot" :style="{ background: acc.color || '#1E4E79' }" />
            <div>
              <div class="acc-name">{{ acc.accountName }}</div>
              <div class="cn-muted">
                {{ ACCOUNT_TYPE_LABELS[acc.accountType] }}
                <span v-if="Number(acc.currentBalance) < 0" class="neg-badge">负余额</span>
              </div>
            </div>
          </div>
          <div class="acc-bal" :class="{ neg: Number(acc.currentBalance) < 0 }">
            <PrivacyAmount :value="acc.currentBalance" prefix="¥" />
          </div>
        </button>
      </div>
    </van-popup>
  </div>
</template>

<style scoped>
.picker-title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 12px;
  text-align: center;
}
.acc-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 45vh;
  overflow-y: auto;
}
.acc-row {
  border: 1px solid #E5E7EB;
  background: #fff;
  border-radius: 12px;
  padding: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  text-align: left;
  cursor: pointer;
}
.acc-row.active {
  border-color: var(--cn-primary);
  background: var(--cn-primary-soft);
}
.acc-left {
  display: flex;
  align-items: center;
  gap: 10px;
}
.acc-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}
.acc-name {
  font-size: 14px;
  font-weight: 600;
  color: #111827;
}
.acc-bal {
  font-size: 14px;
  font-weight: 600;
  color: #111827;
}
.acc-bal.neg {
  color: var(--cn-expense);
}
.neg-badge {
  display: inline-block;
  margin-left: 4px;
  padding: 0 5px;
  border-radius: 4px;
  background: var(--cn-expense-soft);
  color: var(--cn-expense);
  font-size: 10px;
}
</style>
