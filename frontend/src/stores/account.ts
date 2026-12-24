import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { accountApi } from '@/api/account'
import type { AccountVO } from '@/types/domain'

export const useAccountStore = defineStore('account', () => {
  const accounts = ref<AccountVO[]>([])
  const totalBalance = ref('0.00')

  const activeAccounts = computed(() => accounts.value.filter((a) => a.status === 1))
  const defaultAccount = computed<AccountVO | null>(() => {
    const list = activeAccounts.value
    return list.find((a) => a.isDefault === 1) || list[0] || null
  })

  async function fetchAccounts(bookId: number, includeHidden = false) {
    const summary = await accountApi.list(bookId, includeHidden)
    accounts.value = summary.accounts
    totalBalance.value = summary.totalBalance
    return summary
  }

  function reset() {
    accounts.value = []
    totalBalance.value = '0.00'
  }

  return {
    accounts,
    totalBalance,
    activeAccounts,
    defaultAccount,
    fetchAccounts,
    reset
  }
})
