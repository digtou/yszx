import { request } from '@/api/request'

/**
 * 首页接口（04 §4.2 P-H01~P-H03）。
 * P-H01/P-H02 公开；P-H03 需登录（未登录调用返回 401，前端按登录态隐藏区块）。
 */

export interface PlatformStats {
  studentCount: number
  questionCount: number
  interviewCount: number
  /** 好评率（overall_score>=8 占比，整数百分比，D4-3） */
  goodRate: number
}

export interface HotStage {
  stageId: number
  subjectId: number
  subjectName: string
  stageName: string
  questionCount: number
}

export interface WeekTrendItem {
  /** yyyy-MM-dd（上海日界） */
  date: string
  count: number
}

export interface LearningOverview {
  learningStats: {
    consecutiveDays: number
    accuracyRate: number
    totalPracticeCount: number
  }
  weekTrend: WeekTrendItem[]
  todayCount: number
  guideFinished: boolean
}

/** P-H01 平台数据（公开） */
export const getPlatformStats = () => request.get<PlatformStats>('/home/platform-stats')

/** P-H02 热门阶段（公开） */
export const getHotStages = () => request.get<HotStage[]>('/home/hot-stages')

/** P-H03 学习概览（登录） */
export const getLearningOverview = () => request.get<LearningOverview>('/home/learning-overview')
