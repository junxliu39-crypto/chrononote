import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { authApi } from '@/api/auth'
import { storage } from '@/utils/storage'
import { useBookStore } from './book'
import { useAccountStore } from './account'
import { useCategoryStore } from './category'
import type { AuthTokenVO, UserVO } from '@/types/domain'

export const useUserStore = defineStore('user', () => {
  const user = ref<UserVO | null>(null)
  const accessToken = ref(storage.getAccessToken())
  const hideAmounts = ref(storage.getHideAmounts())
  const isAuthenticated = computed(() => Boolean(accessToken.value))

  function resetDomainStores() {
    useBookStore().reset()
    useAccountStore().reset()
    useCategoryStore().reset()
  }

  function setSession(tokens: AuthTokenVO) {
    if (user.value && user.value.id !== tokens.user.id) {
      resetDomainStores()
    }
    accessToken.value = tokens.accessToken
    storage.setAccessToken(tokens.accessToken)
    storage.setRefreshToken(tokens.refreshToken)
    user.value = tokens.user
  }

  async function loadProfile() {
    if (!accessToken.value) return null
    user.value = await authApi.getProfile()
    return user.value
  }

  function toggleHideAmounts() {
    hideAmounts.value = !hideAmounts.value
    storage.setHideAmounts(hideAmounts.value)
  }

  async function logout() {
    const rt = storage.getRefreshToken()
    try {
      await authApi.logout(rt)
    } catch {
      // ignore network error on logout
    }
    storage.clearTokens()
    resetDomainStores()
    accessToken.value = ''
    user.value = null
  }

  return {
    user,
    accessToken,
    hideAmounts,
    isAuthenticated,
    setSession,
    loadProfile,
    toggleHideAmounts,
    logout
  }
})
