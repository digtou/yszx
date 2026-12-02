import { request } from '@/api/request'

/**
 * 学习路线接口（04 §5.7 A-R01~A-R11）。
 * 路线允许重名；A-R01 全量返回卡片（不分页）。
 */

export interface CoursePreviewItem {
  courseId: number
  name: string
  bvid: string | null
  durationMinutes: number
}

export interface RouteCard {
  id: number
  name: string
  icon: string | null
  subjectId: number
  subjectName: string
  subjectIcon: string | null
  targetEducation: string | null
  description: string | null
  status: number
  statusLabel: string
  courseCount: number
  totalDurationMinutes: number
  coursePreview: CoursePreviewItem[]
}

export interface RouteCourseItem {
  courseId: number
  name: string
  bvid: string | null
  durationMinutes: number
  sortOrder: number
}

export interface RouteDetail extends RouteCard {
  courses: RouteCourseItem[]
}

export interface RouteSaveRequest {
  name: string
  subjectId: number
  targetEducation: string | null
  icon: string | null
  description: string | null
  status?: number | null
}

export interface SubjectOption {
  id: number
  name: string
}

export interface CandidateItem {
  courseId: number
  name: string
  bvid: string | null
  durationMinutes: number
  added: boolean
}

export interface CandidateGroup {
  subjectId: number | null
  subjectName: string
  mainSubject: boolean
  courses: CandidateItem[]
}

export interface CandidatesResponse {
  routeId: number
  groups: CandidateGroup[]
}

export interface AddCoursesResponse {
  addedCount: number
  skippedCount: number
}

/** A-R01 路线卡片列表（全量） */
export const getRoutes = () => request.get<RouteCard[]>('/routes')

/** A-R10 学科字典（表单下拉） */
export const getRouteSubjectOptions = () => request.get<SubjectOption[]>('/routes/subject-options')

/** A-R02 新建路线（返回新 id，供弹窗第二步追加课程） */
export const createRoute = (data: RouteSaveRequest) =>
  request.post<{ id: number }>('/routes', data)

/** A-R03 编辑路线基本信息 */
export const updateRoute = (id: number, data: RouteSaveRequest) =>
  request.put<void>(`/routes/${id}`, data)

/** A-R04 启用/禁用 */
export const updateRouteStatus = (id: number, status: number) =>
  request.put<void>(`/routes/${id}/status`, { status })

/** A-R05 删除路线（级联逻辑删除 route_course） */
export const deleteRoute = (id: number) => request.delete<void>(`/routes/${id}`)

/** A-R06 路线详情 */
export const getRouteDetail = (id: number) => request.get<RouteDetail>(`/routes/${id}/detail`)

/** A-R07 从课程库批量添加（幂等跳过已添加） */
export const addRouteCourses = (id: number, courseIds: number[]) =>
  request.post<AddCoursesResponse>(`/routes/${id}/courses`, { courseIds })

/** A-R08 移除路线课程 */
export const removeRouteCourse = (id: number, courseId: number) =>
  request.delete<void>(`/routes/${id}/courses/${courseId}`)

/** A-R09 学习顺序重排（全量有序数组） */
export const sortRouteCourses = (id: number, courseIds: number[]) =>
  request.put<void>(`/routes/${id}/courses/sort`, { courseIds })

/** A-R11 候选课程（弹窗数据源） */
export const getRouteCandidates = (id: number, keyword?: string) =>
  request.get<CandidatesResponse>(`/routes/${id}/course-candidates`, { params: { keyword } })

/** 时长（分钟）→ 展示「小时:分钟」 */
export function formatDuration(minutes: number): string {
  const h = Math.floor(minutes / 60)
  const m = minutes % 60
  return `${h}:${String(m).padStart(2, '0')}`
}
