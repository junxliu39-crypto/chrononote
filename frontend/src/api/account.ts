import { http, unwrap } from './http'
import type { PageResult } from '@/types/api'
import type { AccountLedgerVO, AccountSummaryVO, AccountType, AccountVO, ReconcileResultVO } from '@/types/domain'

export const accountApi = {
  list: (bookId: number, includeHidden = false) =>
    unwrap<AccountSummaryVO>(http.get('/accounts', { params: { bookId, includeHidden } })),
  create: (payload: {
    bookId: number
    accountName: string
    accountType: AccountType
    initialBalance?: string | number
    icon?: string
    color?: string
    isDefault?: boolean
    isHidden?: boolean
  }) => unwrap<AccountVO>(http.post('/accounts', payload)),
  update: (id: number, payload: {
    accountName?: string
    accountType?: AccountType
    icon?: string
    color?: string
    isDefault?: boolean
    isHidden?: boolean
  }) => unwrap<AccountVO>(http.put(`/accounts/${id}`, payload)),
  updateStatus: (id: number, status: 0 | 1) =>
    unwrap<AccountVO>(http.patch(`/accounts/${id}/status`, { status })),
  ledgers: (id: number, pageNum = 1, pageSize = 20) =>
    unwrap<PageResult<AccountLedgerVO>>(http.get(`/accounts/${id}/ledger`, { params: { pageNum, pageSize } })),
  adjust: (id: number, payload: { actualBalance: string | number; reason?: string }, idempotencyKey?: string) =>
    unwrap<AccountVO>(http.post(`/accounts/${id}/adjust`, payload, {
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined
    })),
  reconcile: (id: number) => unwrap<ReconcileResultVO>(http.get(`/accounts/${id}/reconcile`))
}
