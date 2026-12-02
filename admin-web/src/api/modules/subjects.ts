import { request } from '@/api/request'

/**
 * 学科/阶段管理接口（04 §5.3 A-S01~A-S11）。
 * A-S02 学科卡片全量返回（小规模字典白名单）。
 */

export interface SubjectStats {
  subjectCount: number
  subjectWithStageCount: number
  stageCount: number
  questionCount: number
}

export interface StageItem {
  id: number
  name: string
  icon: string | null
  sortOrder: number
  status: number
  questionCount: number
}

export interface SubjectCard {
  id: number
  name: string
  icon: string
  description: string
  themeColor: string
  sortOrder: number
  courseCount: number
  routeCount: number
  questionCount: number
  stages: StageItem[]
}

export interface SubjectSaveRequest {
  name: string
  icon: string
  description: string
  sortOrder: number | null
  themeColor: string
}

export interface StageSaveRequest {
  name: string
  icon: string | null
  sortOrder: number | null
}

export interface SortRequest {
  id: number
  move: 'up' | 'down'
}

/** A-S01 统计卡 */
export const getSubjectStats = () => request.get<SubjectStats>('/subjects/stats')

/** A-S02 学科卡片列表（全量，含全部未删除阶段） */
export const getSubjectCards = () => request.get<SubjectCard[]>('/subjects')

/** A-S03 新增学科 */
export const createSubject = (data: SubjectSaveRequest) => request.post<void>('/subjects', data)

/** A-S04 编辑学科 */
export const updateSubject = (id: number, data: SubjectSaveRequest) =>
  request.put<void>(`/subjects/${id}`, data)

/** A-S05 学科排序（逐次一格，首/末位空操作） */
export const sortSubject = (data: SortRequest) => request.put<void>('/subjects/sort', data)

/** A-S06 删除学科（有关联内容 30007 阻断） */
export const deleteSubject = (id: number) => request.delete<void>(`/subjects/${id}`)

/** A-S07 新增阶段 */
export const createStage = (subjectId: number, data: StageSaveRequest) =>
  request.post<void>(`/subjects/${subjectId}/stages`, data)

/** A-S08 编辑阶段 */
export const updateStage = (subjectId: number, id: number, data: StageSaveRequest) =>
  request.put<void>(`/subjects/${subjectId}/stages/${id}`, data)

/** A-S09 阶段排序（同学科内逐次一格） */
export const sortStage = (subjectId: number, data: SortRequest) =>
  request.put<void>(`/subjects/${subjectId}/stages/sort`, data)

/** A-S10 阶段启用/停用 */
export const updateStageStatus = (subjectId: number, id: number, status: number) =>
  request.put<void>(`/subjects/${subjectId}/stages/${id}/status`, { status })

/** A-S11 删除阶段（下有题目 30007 阻断） */
export const deleteStage = (subjectId: number, id: number) =>
  request.delete<void>(`/subjects/${subjectId}/stages/${id}`)
