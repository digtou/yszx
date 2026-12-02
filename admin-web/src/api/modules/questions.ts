import { request } from '@/api/request'

/**
 * 题库管理接口（04 §5.5 A-Q01~A-Q15）。
 * 状态机：新增/导入→待审核(3)；审核通过→已上架(1)；不通过→已驳回(5)；
 * 上架 on=已下架(2)→待审核(3)；下架 off=已上架(1)→已下架(2)；重新提交=已驳回→待审核。
 */

export interface StageItem {
  id: number
  name: string
}

export interface StageGroup {
  subjectId: number
  subjectName: string
  stages: StageItem[]
}

export interface QuestionStats {
  total: number
  published: number
  pending: number
  singleCount: number
  multiCount: number
  judgeCount: number
  shortCount: number
  /** 按学科分组的阶段字典（D4-14，页面只依赖 question:*） */
  stages: StageGroup[]
}

export interface QuestionRow {
  id: number
  content: string
  stageId: number
  stageName: string
  subjectId: number | null
  subjectName: string | null
  type: number
  difficulty: number
  status: number
  rejectReason: string | null
  tags: string | null
  createdAt: string
}

export interface QuestionPage {
  list: QuestionRow[]
  total: number
  page: number
  pageSize: number
}

export interface OptionItem {
  optionKey: string
  optionText: string
  isCorrect: boolean
}

export interface QuestionDetail {
  id: number
  stageId: number
  stageName: string
  subjectId: number | null
  subjectName: string | null
  type: number
  difficulty: number
  content: string
  options: OptionItem[]
  answer: string | null
  analysis: string | null
  tags: string | null
  status: number
  rejectReason: string | null
  createdAt: string
  doneCount: number
  correctCount: number
  accuracyRate: number
}

export interface OptionInput {
  text: string
  correct: boolean
}

export interface QuestionSaveRequest {
  stageId: number
  type: number
  difficulty: number
  content: string
  options: OptionInput[] | null
  answer: string | null
  analysis: string | null
  tags: string | null
}

export interface ImportRow {
  row: number
  content: string
  typeLabel: string
  difficultyLabel: string
  stageName: string
  subjectName: string
  optionCount: number
  answerSummary: string
}

export interface ImportWarning {
  row: number
  reason: string
}

export interface ImportPreview {
  fileName: string
  fileSize: number
  totalCount: number
  warningCount: number
  rows: ImportRow[]
  warnings: ImportWarning[]
  previewToken: string
}

export interface BatchStatusResult {
  updatedCount: number
  skippedCount: number
}

/** 题型枚举（DB 数值直传，Q7） */
export const TYPE_OPTIONS = [
  { value: 1, label: '单选' },
  { value: 2, label: '多选' },
  { value: 3, label: '判断' },
  { value: 4, label: '简答' },
]

export const DIFFICULTY_OPTIONS = [
  { value: 1, label: '简单' },
  { value: 2, label: '中等' },
  { value: 3, label: '困难' },
]

export const STATUS_OPTIONS = [
  { value: 1, label: '已上架' },
  { value: 2, label: '已下架' },
  { value: 3, label: '待审核' },
  { value: 5, label: '已驳回' },
]

export function typeLabel(type: number): string {
  return TYPE_OPTIONS.find((o) => o.value === type)?.label ?? ''
}

export function difficultyLabel(value: number): string {
  return DIFFICULTY_OPTIONS.find((o) => o.value === value)?.label ?? ''
}

export function statusLabel(value: number): string {
  return STATUS_OPTIONS.find((o) => o.value === value)?.label ?? ''
}

/** A-Q01 统计卡 + 阶段字典 */
export const getQuestionStats = () => request.get<QuestionStats>('/questions/stats')

/** A-Q02 题目列表 */
export const getQuestionList = (params: {
  keyword?: string
  subjectId?: number
  stageId?: number
  type?: number
  difficulty?: number
  status?: number
  page?: number
  pageSize?: number
}) => request.get<QuestionPage>('/questions', { params })

/** A-Q03 题目详情 */
export const getQuestionDetail = (id: number) => request.get<QuestionDetail>(`/questions/${id}`)

/** A-Q04 新增题目（初始状态待审核） */
export const createQuestion = (data: QuestionSaveRequest) => request.post<void>('/questions', data)

/** A-Q05 编辑题目（全量覆盖，保持原状态） */
export const updateQuestion = (id: number, data: QuestionSaveRequest) =>
  request.put<void>(`/questions/${id}`, data)

/** A-Q06 删除题目 */
export const deleteQuestion = (id: number) => request.delete<void>(`/questions/${id}`)

/** A-Q07 审核（pass=true→已上架；false→已驳回，原因必填） */
export const auditQuestion = (id: number, pass: boolean, rejectReason?: string) =>
  request.post<void>(`/questions/${id}/audit`, { pass, rejectReason: rejectReason || null })

/** A-Q08 上架/下架（on=已下架→待审核；off=已上架→已下架） */
export const changeQuestionStatus = (id: number, action: 'on' | 'off') =>
  request.post<void>(`/questions/${id}/status`, { action })

/** A-Q09 重新提交（已驳回→待审核） */
export const resubmitQuestion = (id: number) => request.post<void>(`/questions/${id}/resubmit`)

/** A-Q10 批量上下架（仅可流转行执行） */
export const batchQuestionStatus = (ids: number[], action: 'on' | 'off') =>
  request.post<BatchStatusResult>('/questions/batch-status', { ids, action })

/** A-Q11 批量删除 */
export const batchDeleteQuestions = (ids: number[]) =>
  request.delete<void>('/questions/batch', { data: { ids } })

/** A-Q12 导入预览（两段式①） */
export const previewQuestionImport = (file: File) => {
  const form = new FormData()
  form.append('file', file)
  return request.post<ImportPreview>('/questions/import/preview', form)
}

/** A-Q13 确认导入（两段式②） */
export const confirmQuestionImport = (previewToken: string) =>
  request.post<{ totalCount: number }>('/questions/import/confirm', { previewToken })

/** A-Q14 下载导入模板 */
export async function downloadQuestionTemplate(): Promise<void> {
  const blob = (await request.get<Blob>('/questions/import/template', {
    responseType: 'blob',
  })) as unknown as Blob
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = 'question_import_template.xlsx'
  a.click()
  URL.revokeObjectURL(url)
}

/** A-Q15 导出题目（按当前筛选，同步下载流） */
export async function exportQuestions(params: {
  keyword?: string
  subjectId?: number
  stageId?: number
  type?: number
  difficulty?: number
  status?: number
}): Promise<void> {
  const blob = (await request.get<Blob>('/questions/export', {
    params,
    responseType: 'blob',
  })) as unknown as Blob
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `questions_export_${new Date().toISOString().slice(0, 10).replace(/-/g, '')}.xlsx`
  a.click()
  URL.revokeObjectURL(url)
}
