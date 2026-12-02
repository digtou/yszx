import { request } from '@/api/request'

/**
 * 个人中心接口（04 §4.8 P-M01/P-M02/P-M05）。
 * P-M03（修改密码）、P-M04（新手引导）待后续轮次接入。
 */

/** P-M01 个人信息 */
export interface StudentProfile {
  id: number
  nickname: string
  /** 脱敏手机号（138****1234，只读） */
  mobile: string
  email: string | null
  /** 0 保密 / 1 男 / 2 女 */
  gender: number
  preferredSubjectId: number | null
  avatar: string | null
  guideFinished: boolean
  stats: {
    practiceCount: number
    interviewCount: number
    wrongQuestionCount: number
  }
  study: {
    /** 累计去重学习天数（上海日界，非连续） */
    totalDays: number
    /** 整数百分比 */
    accuracyRate: number
  }
}

/** P-M02 修改资料（全量提交：空字段即清空，gender 缺省保留原值） */
export interface ProfileUpdateRequest {
  nickname: string
  email?: string | null
  gender?: number | null
  preferredSubjectId?: number | null
  avatar?: string | null
}

/** P-M01 个人信息（登录） */
export const getProfile = () => request.get<StudentProfile>('/profile')

/** P-M02 修改资料（返回修改后的最新信息） */
export const updateProfile = (data: ProfileUpdateRequest) =>
  request.put<StudentProfile>('/profile', data)

/** P-M05 上传头像（JPG/PNG ≤5MB；前端 canvas 裁剪 200×200 后上传），返回站内 /files 直链 */
export const uploadAvatar = (file: File) => {
  const form = new FormData()
  form.append('file', file)
  return request.post<{ url: string }>('/files/avatar', form)
}
