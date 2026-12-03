import { request } from '@/api/request'
import type { PracticeStartResult } from '@/api/modules/practice'

/**
 * 错题本接口（04 §4.5 P-W01~P-W05），需学员登录。
 */

/** P-W01 高频错题 Top3 项 */
export interface WrongTopItem {
  questionId: number
  content: string
  errorCount: number
}

/** P-W01 错题统计 */
export interface WrongStats {
  total: number
  toReviewCount: number
  masteredCount: number
  /** 掌握率整数百分比 */
  masteryRate: number
  top3: WrongTopItem[]
}

/** P-W02 选项（仅 key + text；判断/简答为空数组） */
export interface WrongOption {
  key: string
  text: string
}

/** P-W02 错题列表项 */
export interface WrongBookItem {
  id: number
  questionId: number
  type: number
  content: string
  options: WrongOption[]
  /** 组装的正确答案（单选=标识 / 多选=标识集合 / 判断=正确错误 / 简答=参考答案） */
  correctAnswer: string | null
  /** last_answer 快照原样（你的答案） */
  userAnswer: string | null
  analysis: string | null
  errorCount: number
  correctedCount: number
  /** 1 待复习 / 2 已掌握 */
  status: number
  /** 最近答错时间（上海展示时区） */
  lastWrongAt: string | null
}

/** P-W02 分页结果 */
export interface WrongPage {
  list: WrongBookItem[]
  total: number
  page: number
  pageSize: number
}

/** P-W01 错题统计 */
export const getWrongStats = () => request.get<WrongStats>('/wrong-questions/stats')

/** P-W02 错题列表（status/type/days/sort 筛选排序 + 分页） */
export const getWrongList = (params: {
  status?: number
  type?: number
  days?: number
  sort?: 'recent' | 'count'
  page?: number
  pageSize?: number
}) => request.get<WrongPage>('/wrong-questions', { params })

/** P-W03 错题重做组卷（按题目 id，保持请求顺序；practiceId 由练习页自行持有） */
export const redoStart = (ids: number[]) =>
  request.post<PracticeStartResult>('/wrong-questions/redo-start', { ids })

/** P-W04 标记已掌握（仅待复习可标记，幂等） */
export const markWrongMastered = (id: number) =>
  request.post<void>(`/wrong-questions/${id}/mastered`)

/** P-W05 移除错题（不删除题目本身） */
export const removeWrong = (id: number) => request.delete<void>(`/wrong-questions/${id}`)
