const KEYS = {
  accessToken: 'cn_access_token',
  refreshToken: 'cn_refresh_token',
  hideAmounts: 'cn_hide_amounts',
  lastTxType: 'cn_last_tx_type',
  recentCategories: 'cn_recent_categories',
  activeBookId: 'cn_active_book_id'
}

export const storage = {
  getAccessToken: () => localStorage.getItem(KEYS.accessToken) || '',
  setAccessToken: (v: string) => localStorage.setItem(KEYS.accessToken, v),
  getRefreshToken: () => localStorage.getItem(KEYS.refreshToken) || '',
  setRefreshToken: (v: string) => localStorage.setItem(KEYS.refreshToken, v),
  clearTokens: () => {
    localStorage.removeItem(KEYS.accessToken)
    localStorage.removeItem(KEYS.refreshToken)
  },
  getHideAmounts: () => localStorage.getItem(KEYS.hideAmounts) === '1',
  setHideAmounts: (v: boolean) => localStorage.setItem(KEYS.hideAmounts, v ? '1' : '0'),
  getLastTxType: () => (localStorage.getItem(KEYS.lastTxType) as 'EXPENSE' | 'INCOME' | 'TRANSFER') || 'EXPENSE',
  setLastTxType: (v: 'EXPENSE' | 'INCOME' | 'TRANSFER') => localStorage.setItem(KEYS.lastTxType, v),
  getActiveBookId: () => {
    const raw = localStorage.getItem(KEYS.activeBookId)
    return raw ? Number(raw) : null
  },
  setActiveBookId: (id: number | null) => {
    if (id === null) localStorage.removeItem(KEYS.activeBookId)
    else localStorage.setItem(KEYS.activeBookId, String(id))
  },
  getRecentCategoryIds: (type: 'EXPENSE' | 'INCOME'): number[] => {
    try {
      const raw = localStorage.getItem(`${KEYS.recentCategories}_${type}`)
      return raw ? JSON.parse(raw) : []
    } catch {
      return []
    }
  },
  pushRecentCategoryId: (type: 'EXPENSE' | 'INCOME', id: number) => {
    const prev = storage.getRecentCategoryIds(type).filter((x) => x !== id)
    prev.unshift(id)
    localStorage.setItem(`${KEYS.recentCategories}_${type}`, JSON.stringify(prev.slice(0, 6)))
  }
}
