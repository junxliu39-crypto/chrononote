import { http, unwrap } from './http'
import type { PageResult } from '@/types/api'
import type { TransactionDetailVO, TransactionQuery, TransactionType, TransactionVO } from '@/types/domain'

export const transactionApi = {
  list: (query: TransactionQuery) =>
    unwrap<PageResult<TransactionVO>>(http.get('/transactions', { params: query })),
  detail: (id: number) => unwrap<TransactionDetailVO>(http.get(`/transactions/${id}`)),
  create: (payload: {
    bookId: number
    transactionType: 'EXPENSE' | 'INCOME'
    categoryId: number
    accountId: number
    amount: string | number
    transactionDate: string
    merchant?: string
    remark?: string
  }, idempotencyKey?: string) =>
    unwrap<TransactionVO>(http.post('/transactions', payload, {
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined
    })),
  transfer: (payload: {
    bookId: number
    fromAccountId: number
    toAccountId: number
    amount: string | number
    transactionDate: string
    remark?: string
  }, idempotencyKey?: string) =>
    unwrap<TransactionVO>(http.post('/transactions/transfer', payload, {
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined
    })),
  update: (id: number, payload: {
    transactionType: TransactionType
    categoryId?: number
    accountId?: number
    fromAccountId?: number
    toAccountId?: number
    amount: string | number
    transactionDate: string
    merchant?: string
    remark?: string
  }) => unwrap<TransactionVO>(http.put(`/transactions/${id}`, payload)),
  remove: (id: number) => unwrap<void>(http.delete(`/transactions/${id}`)),
  reverse: (id: number) => unwrap<void>(http.post(`/transactions/${id}/reverse`))
}
