import { request } from '@/api/request'

/**
 * 题库浏览接口（04 §4.3 P-B01~P-B04），公开可访问（D4-2 游客可浏览）。
 * P-B04 可选认证：携带有效令牌时追加 answer/analysis/inWrongBook。
 */

/** P-B01 学科列表项 */
export interface PortalSubject {
  id: number
  name: string
  icon: string
  description: string | null
  /** 该学科下启用阶段数 */
  stageCount: number
  sortOrder: number
}

/** P-B02 阶段列表项 */
export interface PortalStage {
  id: number
  name: string
  icon: string | null
  /** 该阶段已上架题目数 */
  questionCount: number
  sortOrder: number
}

/** 分页结果（§2.4） */
export interface PageResult<T> {
  list: T[]
  total: number
  page: number
  pageSize: number
}

/** P-B03 题目列表项（不含选项/答案/解析） */
export interface QuestionListItem {
  id: number
  type: number
  difficulty: number
  content: string
  subjectName: string
  stageName: string
  tags: string[]
  doneCount: number
  accuracyRate: number
}

/** P-B04 选项（仅 key + text，正误经 answer 映射） */
export interface QuestionDetailOption {
  key: string
  text: string
}

/** P-B04 题目详情（匿名仅题干 + 选项，登录后含 answer/analysis/inWrongBook） */
export interface QuestionDetail {
  id: number
  type: number
  difficulty: number
  content: string
  subjectName: string
  stageName: string
  tags: string[]
  options: QuestionDetailOption[]
  answer?: string
  analysis?: string
  inWrongBook?: boolean
}

/** P-B01 学科列表（公开） */
export const getSubjects = () => request.get<PortalSubject[]>('/subjects')

/** P-B02 阶段列表（公开） */
export const getSubjectStages = (subjectId: number) =>
  request.get<PortalStage[]>(`/subjects/${subjectId}/stages`)

/** P-B03 题目列表（公开浏览） */
export const getQuestionList = (params: {
  subjectId?: number
  stageId?: number
  type?: number
  difficulty?: number
  keyword?: string
  page?: number
  pageSize?: number
}) => request.get<PageResult<QuestionListItem>>('/questions', { params })

/** P-B04 题目详情（可选认证） */
export const getQuestionDetail = (id: number) =>
  request.get<QuestionDetail>(`/questions/${id}`)
