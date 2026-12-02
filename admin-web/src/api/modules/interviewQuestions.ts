import { request } from '@/api/request'

/**
 * 面试题库管理接口（04 §5.6，本轮落地 8 个：A-I01~A-I05、A-I07、A-I08、A-I15）。
 * 主题自由输入（D4-20）、筛选按文本模糊匹配（D4-21）；学科字典复用 A-S02（D4-22）。
 */

export interface InterviewQuestionRow {
  id: number
  content: string
  topic: string | null
  difficulty: number
  tags: string[]
  subjectId: number
  subjectName: string
  sourceType: number
  sourceDocName: string | null
  sourceSeq: number | null
  createdAt: string
}

export interface InterviewQuestionPage {
  list: InterviewQuestionRow[]
  total: number
  page: number
  pageSize: number
}

export interface InterviewQuestionDetail {
  id: number
  subjectId: number
  subjectName: string
  content: string
  referenceAnswer: string | null
  topic: string | null
  difficulty: number
  tags: string[]
  sourceType: number
  sourceDocName: string | null
  sourceSeq: number | null
  status: number
  createdAt: string
  updatedAt: string
}

export interface InterviewQuestionSaveRequest {
  subjectId: number
  content: string
  referenceAnswer: string | null
  topic: string | null
  difficulty: number
  tags: string | null
}

export interface ImportSubjectSummary {
  subjectId: number
  subjectName: string
  count: number
}

export interface ImportRow {
  row: number
  subjectName: string
  content: string
  topic: string | null
  difficulty: number
  tags: string
}

export interface ImportWarning {
  row: number
  reason: string
}

export interface ImportPreview {
  fileName: string
  fileSize: number
  totalCount: number
  subjectSummary: ImportSubjectSummary[]
  warningCount: number
  warnings: ImportWarning[]
  rows: ImportRow[]
  previewToken: string
}

export const DIFFICULTY_OPTIONS = [
  { value: 1, label: '简单' },
  { value: 2, label: '中等' },
  { value: 3, label: '困难' },
]

export function difficultyLabel(value: number): string {
  return DIFFICULTY_OPTIONS.find((o) => o.value === value)?.label ?? ''
}

/** 来源展示（手工录入无源文件；手动导入记文件名 + 数据行序号） */
export function sourceText(row: {
  sourceType: number
  sourceDocName: string | null
  sourceSeq: number | null
}): { main: string; sub: string } {
  if (row.sourceType === 2) {
    return { main: '✍️ 手工录入', sub: '无来源文档' }
  }
  return {
    main: row.sourceDocName ?? '—',
    sub: row.sourceSeq != null ? `第 ${row.sourceSeq} 题` : '',
  }
}

/** A-I01 面试题列表 */
export const getInterviewQuestionList = (params: {
  keyword?: string
  subjectId?: number
  topic?: string
  difficulty?: number
  unclassified?: boolean
  page?: number
  pageSize?: number
}) => request.get<InterviewQuestionPage>('/interview-questions', { params })

/** A-I02 面试题详情 */
export const getInterviewQuestionDetail = (id: number) =>
  request.get<InterviewQuestionDetail>(`/interview-questions/${id}`)

/** A-I03 手工录入题目 */
export const createInterviewQuestion = (data: InterviewQuestionSaveRequest) =>
  request.post<void>('/interview-questions', data)

/** A-I04 编辑题目（全量覆盖，来源不变） */
export const updateInterviewQuestion = (id: number, data: InterviewQuestionSaveRequest) =>
  request.put<void>(`/interview-questions/${id}`, data)

/** A-I05 删除题目 */
export const deleteInterviewQuestion = (id: number) =>
  request.delete<void>(`/interview-questions/${id}`)

/** A-I07 导入预览（两段式①） */
export const previewInterviewImport = (file: File) => {
  const form = new FormData()
  form.append('file', file)
  return request.post<ImportPreview>('/interview-questions/import/preview', form)
}

/** A-I08 确认导入（两段式②） */
export const confirmInterviewImport = (previewToken: string) =>
  request.post<{ totalCount: number }>('/interview-questions/import/confirm', { previewToken })

/** A-I15 下载导入模板 */
export async function downloadInterviewTemplate(): Promise<void> {
  const blob = (await request.get<Blob>('/interview-questions/import/template', {
    responseType: 'blob',
  })) as unknown as Blob
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = 'interview_question_import_template.xlsx'
  a.click()
  URL.revokeObjectURL(url)
}
