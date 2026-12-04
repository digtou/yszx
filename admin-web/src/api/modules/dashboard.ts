import { request } from '@/api/request'
import type { PageResult } from '@/types/api'

/**
 * 数据看板接口（04 §5.2 A-D01~A-D04，权限 dashboard:view）。
 * 指标与趋势后端缓存 5 分钟（D22），最近活动强实时。
 */

/** A-D01 统计卡：4 项累计总数 + 近 7 天新增量（趋势文案前端格式化） */
export interface DashboardOverview {
  subjectCount: number
  subjectTrend: number
  questionCount: number
  questionTrend: number
  userCount: number
  userTrend: number
  interviewCount: number
  interviewTrend: number
}

/** A-D02 单日新增点（date 为上海自然日 yyyy-MM-dd，缺日已补 0） */
export interface UserGrowthPoint {
  date: string
  count: number
}

export interface UserGrowth {
  range: number
  points: UserGrowthPoint[]
}

/** A-D03 分布项：学科已删/缺失时字段缺省，前端兜底为「其他」 */
export interface QuestionDistributionItem {
  subjectId?: number | null
  subjectName?: string | null
  count: number
}

export interface QuestionDistribution {
  items: QuestionDistributionItem[]
}

/** A-D04 最近活动行（operation_log 最新在前，时间为上海展示值） */
export interface ActivityRow {
  id: number
  username: string
  action: string
  targetType: string
  targetName: string
  createdAt: string
}

/** A-D01 统计卡（缓存 5 分钟） */
export const getDashboardOverview = () =>
  request.get<DashboardOverview>('/dashboard/overview')

/** A-D02 用户增长曲线（range 仅 7/30/90） */
export const getUserGrowth = (range: 7 | 30 | 90) =>
  request.get<UserGrowth>('/dashboard/user-growth', { params: { range } })

/** A-D03 题目学科分布 */
export const getQuestionDistribution = () =>
  request.get<QuestionDistribution>('/dashboard/question-distribution')

/** A-D04 最近活动（不缓存） */
export const getRecentActivities = (page?: number, pageSize?: number) =>
  request.get<PageResult<ActivityRow>>('/dashboard/recent-activities', {
    params: { page, pageSize },
  })
