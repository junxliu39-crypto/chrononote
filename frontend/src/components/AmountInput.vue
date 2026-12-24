<script setup lang="ts">
import { applyKeypadKey } from '@/utils/amountKeypad'
import type { TransactionType } from '@/types/domain'

const props = defineProps<{
  modelValue: string
  txType: TransactionType
  submitting?: boolean
  editMode?: boolean
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
  (e: 'save'): void
  (e: 'save-continue'): void
}>()

function press(key: string) {
  emit('update:modelValue', applyKeypadKey(props.modelValue, key))
}
</script>

<template>
  <div class="keypad-wrap">
    <div class="keypad-display" :class="`type-${txType.toLowerCase()}`">
      <span class="keypad-symbol">¥</span>
      <span class="keypad-value tabular-nums">{{ modelValue || '0' }}</span>
      <button type="button" class="keypad-clear" @click="press('CLEAR')">清零</button>
    </div>

    <div class="keypad-grid">
      <button v-for="d in ['1', '2', '3']" :key="d" type="button" class="kp-btn" @click="press(d)">{{ d }}</button>
      <button type="button" class="kp-btn kp-action" aria-label="退格" @click="press('BACKSPACE')">
        <van-icon name="delete-o" size="20" />
      </button>

      <button v-for="d in ['4', '5', '6']" :key="d" type="button" class="kp-btn" @click="press(d)">{{ d }}</button>
      <button
        v-if="!editMode"
        type="button"
        class="kp-btn kp-continue"
        :disabled="submitting"
        @click="emit('save-continue')"
      >
        再记
      </button>
      <div v-else class="kp-btn kp-placeholder" />

      <button v-for="d in ['7', '8', '9']" :key="d" type="button" class="kp-btn" @click="press(d)">{{ d }}</button>
      <button
        type="button"
        class="kp-btn kp-save"
        :class="`bg-${txType.toLowerCase()}`"
        :disabled="submitting"
        @click="emit('save')"
      >
        {{ submitting ? '保存中' : '保存' }}
      </button>

      <button type="button" class="kp-btn kp-zero" @click="press('0')">0</button>
      <button type="button" class="kp-btn" @click="press('.')">.</button>
    </div>
  </div>
</template>

<style scoped>
.keypad-wrap {
  background: #fff;
  border-top: 1px solid #E5E7EB;
  padding: 10px 12px 14px;
}
.keypad-display {
  display: flex;
  align-items: baseline;
  gap: 6px;
  padding: 6px 8px 12px;
  border-bottom: 1px solid #F3F4F6;
  margin-bottom: 10px;
}
.keypad-symbol {
  font-size: 20px;
  font-weight: 600;
}
.keypad-value {
  font-size: 32px;
  font-weight: 700;
  flex: 1;
}
.type-expense { color: var(--cn-expense); }
.type-income { color: var(--cn-income); }
.type-transfer { color: var(--cn-transfer); }
.keypad-clear {
  border: 0;
  background: #F3F4F6;
  color: #4B5563;
  border-radius: 999px;
  padding: 4px 10px;
  font-size: 12px;
  cursor: pointer;
}
.keypad-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  grid-auto-rows: 48px;
  gap: 8px;
}
.kp-btn {
  border: 0;
  border-radius: 10px;
  background: #F4F6F9;
  color: #111827;
  font-size: 20px;
  font-weight: 600;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
}
.kp-btn:active {
  background: #E5E7EB;
}
.kp-zero {
  grid-column: span 2;
}
.kp-action {
  background: #EEF2F7;
  color: #374151;
}
.kp-continue {
  background: var(--cn-primary-soft);
  color: var(--cn-primary);
  font-size: 14px;
}
.kp-save {
  grid-row: span 2;
  color: #fff;
  font-size: 16px;
}
.bg-expense { background: var(--cn-expense); }
.bg-income { background: var(--cn-income); }
.bg-transfer { background: var(--cn-transfer); }
.kp-save:disabled,
.kp-continue:disabled {
  opacity: 0.6;
}
.kp-placeholder {
  background: transparent;
  cursor: default;
}
</style>
