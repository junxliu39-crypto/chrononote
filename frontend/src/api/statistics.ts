import { http, unwrap } from './http'
import type { CategoryStatsVO, OverviewStatsVO, TrendStatsVO } from '@/types/domain'

export const statisticsApi = {
  overview: (bookId: number, startDate: string, endDate: string) =>
    unwrap<OverviewStatsVO>(http.get('/statistics/overview', { params: { bookId, startDate, endDate } })),
  category: (bookId: number, startDate: string, endDate: string, type: 'EXPENSE' | 'INCOME') =>
    unwrap<CategoryStatsVO>(http.get('/statistics/category', { params: { bookId, startDate, endDate, type } })),
  trend: (bookId: number, startDate: string, endDate: string, granularity: 'DAY' | 'MONTH') =>
    unwrap<TrendStatsVO>(http.get('/statistics/trend', { params: { bookId, startDate, endDate, granularity } }))
}
