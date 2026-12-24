import { http } from './http'
import type { TransactionQuery } from '@/types/domain'

export const exportApi = {
  async downloadTransactions(query: Omit<TransactionQuery, 'pageNum' | 'pageSize'>, format: 'csv' | 'xlsx') {
    const res = await http.get('/export/transactions', {
      params: { ...query, format },
      responseType: 'blob'
    })
    const blob = new Blob([res.data], {
      type: format === 'csv'
        ? 'text/csv;charset=utf-8'
        : 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
    })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `拾光记账账单.${format}`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
  }
}
