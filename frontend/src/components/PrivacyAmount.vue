<script setup lang="ts">
import { computed } from 'vue'
import { useUserStore } from '@/stores/user'
import { formatMoney } from '@/utils/money'
import type { TransactionType } from '@/types/domain'

const props = defineProps<{
  value: string | number | null | undefined
  signed?: boolean
  type?: TransactionType
  prefix?: string
}>()

const userStore = useUserStore()

const display = computed(() => {
  if (userStore.hideAmounts) return '****'
  const text = formatMoney(props.value, { signed: props.signed, type: props.type })
  if (props.prefix && !text.startsWith('+') && !text.startsWith('-')) {
    return `${props.prefix}${text}`
  }
  if (props.prefix && text.startsWith('-')) {
    return `-${props.prefix}${text.slice(1)}`
  }
  if (props.prefix && text.startsWith('+')) {
    return `+${props.prefix}${text.slice(1)}`
  }
  return text
})
</script>

<template>
  <span class="tabular-nums">{{ display }}</span>
</template>
