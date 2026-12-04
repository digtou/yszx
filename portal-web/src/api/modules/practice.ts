import { request } from '@/api/request'

/**
 * 刷题练习接口（04 §4.4 P-P01/P-P02），均需学员登录。
 * P-P01 无服务端状态：practiceId 由前端生成，进度由前端本地持久化（02 D16）。
 */

/** P-P01 组卷入参 */
export interface PracticeStartParams {
  /** question 题目卡直接练 / subject 学科阶段组卷 / wrong_redo 错题重做 */
  source: 'question' | 'subject' | 'wrong_redo'
  questionId?: number
  subjectId?: number
  stageId?: number
  /** 题型 1 单选 / 2 多选 / 3 判断 / 4 简答 */
  type?: number
  /** 难度 1 简单 / 2 中等 / 3 困难 */
  difficulty?: number
  /** 题量 1~50（缺省 50） */
  count?: number
  /** 1 顺序 / 2 随机 / 3 考试（限时交卷统一判分） */
  mode?: 1 | 2 | 3
  /** 前端生成的会话标识，服务端原样回传 */
  practiceId?: string
}

/** 选项（不含正误，判分后经 P-P02 返回正确答案） */
export interface PracticeOption {
  key: string
  text: string
}

/** P-P01 题目卡（判断题 options 为空数组，前端按正确/错误渲染） */
export interface PracticeQuestionCard {
  id: number
  type: number
  difficulty: number
  content: string
  options: PracticeOption[]
}

export interface PracticeStartResult {
  practiceId: string
  title: string
  questions: PracticeQuestionCard[]
}

/** P-P02 单题作答（只提交已作答题目） */
export interface PracticeAnswerInput {
  questionId: number
  /** 单选="A"；多选="A,C"；判断="正确"/"错误"；简答=原文 */
  answer: string
  durationSeconds?: number
}

/** 简答 AI 评分卡 */
export interface AiFeedback {
  score: number
  feedback: string
  keyPoints: string[]
  reference: string
}

/** P-P02 判分结果 */
export interface PracticeResultItem {
  questionId: number
  type: number
  isCorrect: boolean
  /** 客观题 10/0；简答 0~10 */
  score: number
  /** 正确答案展示值 */
  answer: string
  analysis: string | null
  aiFeedback?: AiFeedback
  /** true = AI 降级关键词判分，仅供参考 */
  degraded?: boolean
}

export interface PracticeSubmitResult {
  results: PracticeResultItem[]
}

/** P-P01 开始练习 */
export const startPractice = (params: PracticeStartParams) =>
  request.post<PracticeStartResult>('/practice/start', params)

/** P-P02 提交作答（可逐题可批量） */
export const submitPractice = (
  practiceId: string,
  answers: PracticeAnswerInput[],
  mode?: 1 | 2 | 3,
) =>
  // 批量交卷可能含多道简答（AI 批改逐题耗时）→ 超时放宽到 180s
  request.post<PracticeSubmitResult>(
    `/practice/${practiceId}/submit`,
    { answers, mode },
    { timeout: 180_000 },
  )
