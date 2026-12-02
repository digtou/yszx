import { request } from '@/api/request'

/**
 * 学员管理接口（04 §5.8 A-U01~A-U08）。
 * 管理端手机号不脱敏（注 1）；统计按当前页批量聚合（注 2）。
 */

export interface StudentRow {
  id: number
  nickname: string
  avatar: string | null
  mobile: string
  createdAt: string
  lastLoginAt: string | null
  status: number
  studyDays: number
  practiceCount: number
  interviewCount: number
}

export interface StudentPage {
  list: StudentRow[]
  total: number
  page: number
  pageSize: number
}

export interface StudentDetail {
  id: number
  nickname: string
  avatar: string | null
  mobile: string
  email: string | null
  gender: number
  createdAt: string
  lastLoginAt: string | null
  status: number
  studyDays: number
  courseCount: number
  practiceCount: number
  accuracyRate: number
  interviewCount: number
}

export interface InterviewRecord {
  id: number
  completedAt: string
  subjectName: string | null
  difficulty: number
  questionCount: number
  /** DECIMAL(3,1)，满分 10.0，可为空 */
  overallScore: number | null
}

export interface InterviewPage {
  list: InterviewRecord[]
  total: number
  page: number
  pageSize: number
}

export const STATUS_OPTIONS = [
  { value: 1, label: '已启用' },
  { value: 0, label: '已禁用' },
]

export const GENDER_OPTIONS = [
  { value: 0, label: '保密' },
  { value: 1, label: '男' },
  { value: 2, label: '女' },
]

export const DIFFICULTY_OPTIONS = [
  { value: 1, label: '简单' },
  { value: 2, label: '中等' },
  { value: 3, label: '困难' },
]

export function statusLabel(value: number): string {
  return STATUS_OPTIONS.find((o) => o.value === value)?.label ?? ''
}

export function genderLabel(value: number): string {
  return GENDER_OPTIONS.find((o) => o.value === value)?.label ?? ''
}

export function difficultyLabel(value: number): string {
  return DIFFICULTY_OPTIONS.find((o) => o.value === value)?.label ?? ''
}

/** A-U01 学员列表 */
export const getStudentList = (params: {
  keyword?: string
  status?: number
  page?: number
  pageSize?: number
}) => request.get<StudentPage>('/students', { params })

/** A-U02 启用/禁用 */
export const changeStudentStatus = (id: number, status: number) =>
  request.put<void>(`/students/${id}/status`, { status })

/** A-U03 批量启用/禁用 */
export const batchStudentStatus = (ids: number[], status: number) =>
  request.put<void>('/students/batch-status', { ids, status })

/** A-U04 删除学员 */
export const deleteStudent = (id: number) => request.delete<void>(`/students/${id}`)

/** A-U05 批量删除 */
export const batchDeleteStudents = (ids: number[]) =>
  request.delete<void>('/students/batch', { data: { ids } })

/** A-U06 学员详情 + 学习统计 */
export const getStudentDetail = (id: number) =>
  request.get<StudentDetail>(`/students/${id}/detail`)

/** A-U07 该学员 AI 面试记录（弹窗内分页，默认 5 条/页） */
export const getStudentInterviews = (id: number, page?: number, pageSize?: number) =>
  request.get<InterviewPage>(`/students/${id}/interviews`, { params: { page, pageSize } })

/** A-U08 导出学员列表（按当前筛选，同步下载流） */
export async function exportStudents(params: {
  keyword?: string
  status?: number
}): Promise<void> {
  const blob = (await request.get<Blob>('/students/export', {
    params,
    responseType: 'blob',
  })) as unknown as Blob
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `学员列表_${new Date().toISOString().slice(0, 10).replace(/-/g, '')}.xlsx`
  a.click()
  URL.revokeObjectURL(url)
}
