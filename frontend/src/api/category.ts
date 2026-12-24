import { http, unwrap } from './http'
import type { CategoryVO } from '@/types/domain'

export const categoryApi = {
  listTree: (bookId: number, type?: 'EXPENSE' | 'INCOME', includeDisabled = false) =>
    unwrap<CategoryVO[]>(http.get('/categories', { params: { bookId, type, includeDisabled } })),
  create: (payload: {
    bookId: number
    parentId?: number
    categoryName: string
    categoryType: 'EXPENSE' | 'INCOME'
    icon?: string
    color?: string
    sortNo?: number
  }) => unwrap<CategoryVO>(http.post('/categories', payload)),
  update: (id: number, payload: { categoryName?: string; icon?: string; color?: string; sortNo?: number }) =>
    unwrap<CategoryVO>(http.put(`/categories/${id}`, payload)),
  updateStatus: (id: number, status: 0 | 1) =>
    unwrap<CategoryVO>(http.patch(`/categories/${id}/status`, { status }))
}
