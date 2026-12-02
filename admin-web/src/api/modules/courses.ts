import { request } from '@/api/request'

/**
 * B站课程库接口（04 §5.4 A-C01~A-C08）。
 * 列表宽口径：subjectId=0 =「其他学科」，subjectId>0 含关联学科课程。
 */

export interface SubjectDictItem {
  id: number
  name: string
}

export interface CourseStats {
  courseCount: number
  totalDurationHours: number
  subjectCount: number
  /** 学科字典（sortOrder 升序，供筛选与表单下拉） */
  subjects: SubjectDictItem[]
}

export interface CourseSubjectRef {
  id: number
  name: string | null
}

export interface CourseRow {
  id: number
  name: string
  coverUrl: string | null
  durationMinutes: number
  bvid: string | null
  /** 1 B站 / 2 其他 */
  source: number
  link: string | null
  /** 主学科（null=「其他学科」，Jackson non_null 下键可能省略） */
  subjectId?: number | null
  /** 第一项主学科，其余为关联学科；空 =「其他学科」 */
  subjects: CourseSubjectRef[]
}

export interface CourseSaveRequest {
  name: string
  bvid: string | null
  coverUrl: string | null
  durationMinutes: number
  source: number
  link: string | null
  /** 有序数组：第一个为主学科；[]=「其他学科」（编辑时缺省/null=不修改） */
  subjectIds: number[] | null
}

export interface CoursePage {
  list: CourseRow[]
  total: number
  page: number
  pageSize: number
}

export interface ImportRow {
  row: number
  name: string
  bvid: string
  durationMinutes: number
  sourceLabel: string
  subjectNames: string[]
  action: string
}

export interface ImportWarning {
  row: number
  reason: string
}

export interface ImportPreview {
  fileName: string
  fileSize: number
  totalCount: number
  createCount: number
  updateCount: number
  warningCount: number
  routeReferenceHint: string | null
  rows: ImportRow[]
  warnings: ImportWarning[]
  previewToken: string
}

export interface ImportConfirm {
  createCount: number
  updateCount: number
  totalCount: number
}

/** A-C01 统计卡（含学科字典） */
export const getCourseStats = () => request.get<CourseStats>('/courses/stats')

/** A-C02 课程列表 */
export const getCourseList = (params: {
  keyword?: string
  subjectId?: number
  source?: number
  page?: number
  pageSize?: number
}) => request.get<CoursePage>('/courses', { params })

/** A-C03 新增课程 */
export const createCourse = (data: CourseSaveRequest) => request.post<void>('/courses', data)

/** A-C04 编辑课程 */
export const updateCourse = (id: number, data: CourseSaveRequest) =>
  request.put<void>(`/courses/${id}`, data)

/** A-C05 删除课程 */
export const deleteCourse = (id: number) => request.delete<void>(`/courses/${id}`)

/** A-C06 导入预览（两段式①） */
export const previewImport = (file: File) => {
  const form = new FormData()
  form.append('file', file)
  return request.post<ImportPreview>('/courses/import/preview', form)
}

/** A-C07 确认导入（两段式②） */
export const confirmImport = (previewToken: string) =>
  request.post<ImportConfirm>('/courses/import/confirm', { previewToken })

/** A-C08 下载导入模板（blob，无 RFC 5987 文件名需求——文件名为 ASCII） */
export async function downloadImportTemplate(): Promise<void> {
  const blob = (await request.get<Blob>('/courses/import/template', {
    responseType: 'blob',
  })) as unknown as Blob
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = 'course_import_template.xlsx'
  a.click()
  URL.revokeObjectURL(url)
}

/** 时长（分钟）→ 展示「小时:分钟」 */
export function formatDuration(minutes: number): string {
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  return `${h}:${String(m).padStart(2, '0')}`
}
