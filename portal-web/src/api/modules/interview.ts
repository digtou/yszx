import { request, refreshAccessToken } from '@/api/request'
import { getAccessToken } from '@/utils/token'

/**
 * AI 面试接口（04 §4.7 P-I01~P-I08），需学员登录。
 * P-I03 为 POST + text/event-stream（04 §2.9：fetch + ReadableStream 消费）。
 */

/** P-I01 技术方向项 */
export interface InterviewSubjectOption {
  subjectId: number
  subjectName: string
}

/** P-I01 面试配置 */
export interface InterviewConfig {
  subjects: InterviewSubjectOption[]
  difficulties: number[]
  questionCountOptions: number[]
  defaultCount: number
  /** 今日剩余 AI 面试次数（每日 5 次） */
  remainingCount: number
  /** 单问回答超时（固定 5 分钟） */
  timeoutMinutes: number
}

/** P-I02 发起面试响应（动态抽题：仅返回固定开场白，主问题按作答上下文逐题抽取） */
export interface InterviewStartResult {
  sessionId: string
  /** 固定开场白（自我介绍，不计题数） */
  intro: { content: string }
  questionCount: number
}

/** P-I03 面试推进请求（提交本轮作答，服务端决策追问/抽题/结束） */
export interface InterviewAdvancePayload {
  /** intro 开场白 / question 主问题 / followup 追问 */
  role: 'intro' | 'question' | 'followup'
  /** 题号（intro 不传；question/followup = 当前主问题 order） */
  order?: number
  studentAnswer: string
  /** 本轮作答用时（秒） */
  durationSeconds: number
}

/** P-I03 question 事件：动态抽出的下一主问题 */
export interface InterviewQuestionEvent {
  order: number
  content: string
  source: 'bank' | 'ai'
}

/** P-I03 followup 事件：AI 追问题（不计题数） */
export interface InterviewFollowupEvent {
  content: string
  round: number
}

/** P-I04 结束面试响应 */
export interface InterviewFinishResult {
  reportId: number
  overallScore: number
}

/** P-I05 能力维度 */
export interface InterviewDimension {
  name: string
  score: number
}

/** P-I05 待提升项 */
export interface InterviewWeakness {
  issue: string
  advice: string
}

/** P-I05 能力提升卡 */
export interface InterviewImproveCard {
  title: string
  content: string
}

/** P-I05 逐题回放 */
export interface InterviewQuestionReview {
  order: number
  questionText: string
  studentAnswer: string | null
  score: number
  feedback: string | null
}

/** P-I05 面试报告详情 */
export interface InterviewReport {
  overallScore: number
  /** 相比上一条面试分差（null 不展示） */
  trendDelta: number | null
  dimensions: InterviewDimension[]
  strengths: string[]
  weaknesses: InterviewWeakness[]
  suggestions: string[]
  improveCards: InterviewImproveCard[]
  questionReviews: InterviewQuestionReview[]
  /** 快照题占比 0~1 */
  aiCoverage: number
  recordId: number
  subjectId: number
  subjectName: string
  difficulty: number
  questionCount: number
  answeredCount: number
  totalDuration: number
  completedAt: string
}

/** P-I07 面试记录项 */
export interface InterviewRecordItem {
  recordId: number
  subjectId: number
  subjectName: string
  difficulty: number
  questionCount: number
  overallScore: number | null
  totalDuration: number
  completedAt: string
  /** 报告 id（跳转报告页必须用此 id，而非 recordId）；null = 无报告 */
  reportId: number | null
  hasReport: boolean
}

/** P-I07 分页结果 */
export interface InterviewRecordPage {
  list: InterviewRecordItem[]
  total: number
  page: number
  pageSize: number
}

/** P-I08 面试统计 */
export interface InterviewStats {
  interviewTotal: number
  avgScore: number
  maxScore: number
  totalDuration: number
}

/** P-I01 面试配置 */
export const getInterviewConfig = () => request.get<InterviewConfig>('/interview/config')

/** P-I02 发起面试（每日 5 次配额，用尽 20007） */
export const startInterview = (data: { subjectId: number; difficulty: number; count: number }) =>
  request.post<InterviewStartResult>('/interview/sessions', data)

/** P-I04 结束面试（无请求体）：服务端统一评分 + AI 生成报告（含重试，可达数分钟） */
export const finishInterview = (sessionId: string) =>
  request.post<InterviewFinishResult>(`/interview/sessions/${sessionId}/finish`, undefined, {
    timeout: 360_000,
  })

/** P-I05 面试报告详情 */
export const getInterviewReport = (reportId: number) =>
  request.get<InterviewReport>(`/interview/reports/${reportId}`)

/** P-I06 重新生成报告（重调 AI 覆盖原报告，含重试可达数分钟） */
export const regenerateInterviewReport = (reportId: number) =>
  request.post<InterviewReport>(`/interview/reports/${reportId}/regenerate`, undefined, {
    timeout: 360_000,
  })

/** P-I07 面试记录分页 */
export const getInterviewRecords = (params: { page?: number; pageSize?: number }) =>
  request.get<InterviewRecordPage>('/interview/records', { params })

/** P-I08 面试统计 */
export const getInterviewStats = () => request.get<InterviewStats>('/interview/records/stats')

// ---------- P-I03 面试推进（SSE） ----------

export interface InterviewAdvanceHandlers {
  /** 阶段推进：analyzing = AI 面试官思考中 */
  onStatus?: (phase: 'analyzing') => void
  /** 动态抽出的下一主问题 */
  onQuestion?: (question: InterviewQuestionEvent) => void
  /** AI 追问题（不计题数） */
  onFollowup?: (followup: InterviewFollowupEvent) => void
  /** 全部主问题答完（随后调用 finish 统一评分） */
  onDone?: (message: string) => void
}

/** SSE 流业务错误（如 20008 会话过期 / 20009 出题不足 / 20010 AI 不可用 / 10000 参数） */
export class InterviewStreamError extends Error {
  code: number

  constructor(message: string, code: number) {
    super(message)
    this.name = 'InterviewStreamError'
    this.code = code
  }
}

function parseSseFrame(frame: string, handlers: InterviewAdvanceHandlers): void {
  let event = 'message'
  const dataLines: string[] = []
  for (const rawLine of frame.split('\n')) {
    const line = rawLine.replace(/\r$/, '')
    if (!line || line.startsWith(':')) continue // 空行/心跳注释
    if (line.startsWith('event:')) {
      event = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trimStart())
    }
  }
  if (dataLines.length === 0) return
  let payload: unknown
  try {
    payload = JSON.parse(dataLines.join('\n'))
  } catch {
    return
  }
  if (event === 'status') {
    handlers.onStatus?.((payload as { phase: 'analyzing' }).phase)
  } else if (event === 'question') {
    handlers.onQuestion?.(payload as InterviewQuestionEvent)
  } else if (event === 'followup') {
    handlers.onFollowup?.(payload as InterviewFollowupEvent)
  } else if (event === 'done') {
    handlers.onDone?.((payload as { message: string }).message)
  } else if (event === 'error') {
    const err = payload as { code: number; message: string }
    throw new InterviewStreamError(err.message || '面试推进失败', err.code)
  }
}

/**
 * P-I03 面试推进（POST + text/event-stream）：提交本轮作答，
 * 返回 status → question / followup / done 事件；面试过程中不评分。
 * 认证失败/业务预检失败为 JSON（非 2xx），401(10001) 时静默续期后重试一次。
 */
export async function streamInterviewAdvance(
  sessionId: string,
  payload: InterviewAdvancePayload,
  handlers: InterviewAdvanceHandlers,
): Promise<void> {
  const doFetch = () => {
    const token = getAccessToken()
    return fetch(`/api/portal/v1/interview/sessions/${sessionId}/answers`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: JSON.stringify(payload),
    })
  }

  let res = await doFetch()
  if (res.status === 401 && (await refreshAccessToken())) {
    res = await doFetch()
  }
  if (!res.ok) {
    let message = '请求失败，请稍后重试'
    let code = 0
    try {
      const body = (await res.json()) as { code?: number; message?: string }
      message = body.message || message
      code = body.code || 0
    } catch {
      /* 非 JSON 错误体 */
    }
    throw new InterviewStreamError(message, code)
  }
  if (!res.body) {
    throw new InterviewStreamError('响应为空', 0)
  }

  const reader = res.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  for (;;) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')
    // SSE 帧以空行分隔
    const frames = buffer.split('\n\n')
    buffer = frames.pop() ?? ''
    for (const frame of frames) {
      parseSseFrame(frame, handlers)
    }
  }
  if (buffer.trim()) {
    parseSseFrame(buffer, handlers)
  }
}
