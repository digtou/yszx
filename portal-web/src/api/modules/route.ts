import { request } from '@/api/request'

/**
 * 学习路线接口（04 §4.6 P-R01~P-R03，D4-24），均需学员登录。
 * 页面流程：学科卡片 → 路线 Tab → 有序课程列表 + 标记已学完。
 */

/** P-R01 路线摘要（routes[] 内，按最近学习优先排序） */
export interface RouteBrief {
  id: number
  name: string
  targetEducation: string | null
  description: string | null
  courseCount: number
  completedCourseCount: number
  /** 0~100 整数百分比 */
  progress: number
  /** 最近完成时间（上海展示时区，无记录为 null） */
  lastCompletedAt: string | null
}

/** P-R01 学科节点（学科级进度字段保留但前端不渲染，R11④） */
export interface RouteSubjectNode {
  subjectId: number
  subjectName: string
  subjectIcon: string
  routeCount: number
  courseCount: number
  completedCourseCount: number
  progress: number
  routes: RouteBrief[]
}

/** P-R02 路线课程（sortOrder 即学习顺序） */
export interface RouteCourseItem {
  routeCourseId: number
  courseId: number
  name: string
  bvid: string | null
  durationMinutes: number | null
  /** 1 B站 / 2 其他 */
  source: number
  coverUrl: string | null
  completed: boolean
  sortOrder: number
}

/** P-R02 路线详情 */
export interface RouteDetail {
  id: number
  name: string
  subjectId: number
  targetEducation: string | null
  description: string | null
  courses: RouteCourseItem[]
}

/** P-R03 标记完成后的路线最新进度 */
export interface RouteProgress {
  courseCount: number
  completedCourseCount: number
  progress: number
}

/** P-R01 学科与路线列表 */
export const getRoutes = () => request.get<RouteSubjectNode[]>('/routes')

/** P-R02 路线详情 */
export const getRouteDetail = (id: number) => request.get<RouteDetail>(`/routes/${id}`)

/** P-R03 标记课程已学完（幂等，只能标记不可取消） */
export const completeRouteCourse = (routeCourseId: number, courseId: number) =>
  request.post<RouteProgress>(`/route-courses/${routeCourseId}/complete`, { courseId })
