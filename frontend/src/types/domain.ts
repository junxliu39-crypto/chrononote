export type TransactionType = 'EXPENSE' | 'INCOME' | 'TRANSFER'
export type TransactionStatus = 'ACTIVE' | 'REVERSED' | 'DELETED'
export type AccountType = 'CASH' | 'BANK' | 'E_WALLET' | 'SAVING' | 'INVESTMENT' | 'CREDIT_CARD' | 'OTHER'
export type LedgerType = 'OPENING' | 'EXPENSE' | 'INCOME' | 'TRANSFER_OUT' | 'TRANSFER_IN' | 'REVERSAL' | 'ADJUSTMENT'
export type LedgerDirection = 'IN' | 'OUT'
export type BookType = 'PERSONAL' | 'FAMILY' | 'TRAVEL' | 'CUSTOM'
export type SmsScene = 'REGISTER' | 'LOGIN'
export type PhoneLoginType = 'SMS_CODE' | 'PASSWORD'

export interface UserVO {
  id: number
  username: string
  nickname: string
  phone?: string | null
  email?: string | null
  avatarUrl?: string | null
  baseCurrency: string
  timezone: string
  hasPassword: boolean
}

export interface AuthTokenVO {
  accessToken: string
  refreshToken: string
  expiresIn: number
  isNewUser?: boolean | null
  user: UserVO
}

export interface WeChatConfigVO {
  mode: 'mock' | 'oauth'
  appId: string
  authorizeUrl?: string | null
}

export interface SmsSendVO {
  cooldownSeconds: number
  expiresInSeconds: number
  devCode?: string | null
}

export interface BookVO {
  id: number
  bookName: string
  bookType: BookType
  ownerUserId: number
  baseCurrency: string
  description?: string | null
  isDefault: number
  status: number
  createdAt: string
}

export interface AccountVO {
  id: number
  bookId: number
  accountName: string
  accountType: AccountType
  currencyCode: string
  initialBalance: string
  currentBalance: string
  icon?: string | null
  color?: string | null
  isDefault: number
  isHidden: number
  status: number
  createdAt: string
}

export interface AccountSummaryVO {
  totalBalance: string
  accounts: AccountVO[]
}

export interface AccountLedgerVO {
  id: number
  bookId: number
  accountId: number
  transactionId?: number | null
  ledgerType: LedgerType
  direction: LedgerDirection
  amount: string
  currencyCode: string
  balanceBefore: string
  balanceAfter: string
  remark?: string | null
  createdAt: string
}

export interface ReconcileResultVO {
  accountId: number
  accountName: string
  snapshotBalance: string
  ledgerCalculatedBalance: string
  diff: string
  consistent: boolean
}

export interface CategoryVO {
  id: number
  bookId: number
  parentId: number
  categoryName: string
  categoryType: 'EXPENSE' | 'INCOME'
  icon?: string | null
  color?: string | null
  sortNo: number
  isDefault: number
  status: number
  children: CategoryVO[]
}

export interface TransactionVO {
  id: number
  transactionNo: string
  bookId: number
  userId: number
  transactionType: TransactionType
  categoryId?: number | null
  categoryName?: string | null
  categoryIcon?: string | null
  categoryColor?: string | null
  accountId?: number | null
  accountName?: string | null
  fromAccountId?: number | null
  fromAccountName?: string | null
  toAccountId?: number | null
  toAccountName?: string | null
  amount: string
  currencyCode: string
  transactionDate: string
  merchant?: string | null
  remark?: string | null
  status: TransactionStatus
  createdAt: string
}

export interface OperationLogVO {
  id: number
  action: string
  beforeSnapshot?: string | null
  afterSnapshot?: string | null
  reason?: string | null
  createdAt: string
}

export interface TransactionDetailVO {
  transaction: TransactionVO
  operationLogs: OperationLogVO[]
}

export interface OverviewStatsVO {
  totalIncome: string
  totalExpense: string
  balance: string
  savingsRate?: string | null
  transactionCount: number
}

export interface CategoryStatItemVO {
  categoryId: number
  categoryName: string
  icon?: string | null
  color?: string | null
  amount: string
  percentage: string
  count: number
}

export interface CategoryStatsVO {
  totalAmount: string
  items: CategoryStatItemVO[]
}

export interface TrendPointVO {
  label: string
  income: string
  expense: string
  balance: string
}

export interface TrendStatsVO {
  granularity: 'DAY' | 'MONTH'
  points: TrendPointVO[]
}

export interface TransactionQuery {
  bookId: number
  startDate?: string
  endDate?: string
  type?: TransactionType | ''
  categoryId?: number
  accountId?: number
  minAmount?: string
  maxAmount?: string
  keyword?: string
  includeReversed?: boolean
  pageNum?: number
  pageSize?: number
}

export const ACCOUNT_TYPE_LABELS: Record<AccountType, string> = {
  CASH: '现金',
  BANK: '银行卡',
  E_WALLET: '电子钱包',
  SAVING: '储蓄账户',
  INVESTMENT: '投资账户',
  CREDIT_CARD: '信用卡',
  OTHER: '其他'
}

export const BOOK_TYPE_LABELS: Record<BookType, string> = {
  PERSONAL: '个人账本',
  FAMILY: '家庭账本',
  TRAVEL: '旅行账本',
  CUSTOM: '自定义'
}

export const LEDGER_TYPE_LABELS: Record<LedgerType, string> = {
  OPENING: '期初余额',
  EXPENSE: '支出',
  INCOME: '收入',
  TRANSFER_OUT: '转账转出',
  TRANSFER_IN: '转账转入',
  REVERSAL: '冲正',
  ADJUSTMENT: '余额调整'
}

export const TX_TYPE_LABELS: Record<TransactionType, string> = {
  EXPENSE: '支出',
  INCOME: '收入',
  TRANSFER: '转账'
}
