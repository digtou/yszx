/**
 * 面试本地会话（需求 3.8.2 修订；02 D16：未完成进度仅存前端本地，
 * 服务端仅 Redis 暂存题目快照与作答）。配置页写入、面试页读写、结束清除。
 *
 * 流程：固定开场白自我介绍（不计题数）→ 按作答上下文逐题主问题动态抽取 →
 * 每题主问题 0~2 轮追问（不计题数）→ 全部答完后 finish 统一评分生成报告。
 * 面试过程中不显示得分。
 */

/** 对话消息（带环节标签） */
export interface InterviewChatMessage {
  id: string
  role: 'ai' | 'user'
  /** intro 开场白 / question 主问题 / followup 追问 / notice 结束语 / answer 学员作答 */
  kind: 'intro' | 'question' | 'followup' | 'notice' | 'answer'
  content: string
  /** HH:mm */
  time: string
  /** 关联主问题号（question/followup 消息） */
  order?: number
}

/** 当前待作答环节 */
export interface InterviewCurrent {
  kind: 'intro' | 'question' | 'followup'
  /** 主问题号（intro 无） */
  order?: number
}

/** 已作答主问题 */
export interface InterviewAnsweredItem {
  order: number
  studentAnswer: string
  durationSeconds: number
}

/** 追问轮次 */
export interface InterviewFollowupRound {
  content: string
  answer?: string
  durationSeconds?: number
}

/** 面试本地会话结构 */
export interface InterviewLocalSession {
  sessionId: string
  subjectId: number
  subjectName: string
  difficulty: number
  /** 主问题目标题量（开场白与追问不计入） */
  count: number
  /** 固定开场白题干 */
  introContent: string
  messages: InterviewChatMessage[]
  /** 当前待作答环节（null = 无） */
  current: InterviewCurrent | null
  /** 已抽出的主问题 */
  questions: { order: number; content: string; source: string }[]
  /** 已作答主问题 */
  answers: InterviewAnsweredItem[]
  /** 开场白作答 */
  introAnswer: { studentAnswer: string; durationSeconds: number } | null
  /** 追问轮次（key = 主问题 order） */
  followupRounds: Record<number, InterviewFollowupRound[]>
  /** 累计追问轮数（统计面板） */
  followupCount: number
  /** 累计用时（秒） */
  seconds: number
  /** 本轮（当前作答轮）起始累计秒（倒计时/单轮用时） */
  roundStartSeconds: number
  /** 语音播报开关（默认开） */
  ttsEnabled: boolean
}

const SESSION_KEY = 'yszx_interview_session'

/** 读取本地会话（损坏数据按无会话处理） */
export function loadInterviewSession(): InterviewLocalSession | null {
  try {
    const raw = localStorage.getItem(SESSION_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as InterviewLocalSession
    if (!parsed?.sessionId || typeof parsed.introContent !== 'string') {
      return null
    }
    return parsed
  } catch {
    return null
  }
}

/** 写入本地会话（localStorage 满时静默失败） */
export function saveInterviewSession(session: InterviewLocalSession): void {
  try {
    localStorage.setItem(SESSION_KEY, JSON.stringify(session))
  } catch {
    /* 忽略 */
  }
}

/** 清除本地会话（结束面试后调用） */
export function clearInterviewSession(): void {
  try {
    localStorage.removeItem(SESSION_KEY)
  } catch {
    /* 忽略 */
  }
}

/** 当前时间 HH:mm（消息时间戳） */
export function nowTime(): string {
  return new Date().toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
}

/** 难度枚举 → 文案 */
export function difficultyLabel(difficulty: number): string {
  return difficulty === 1 ? '简单' : difficulty === 3 ? '困难' : '中等'
}

/** 得分配色分级：≥8 绿 / ≥6 橙 / <6 红（报告与记录页使用） */
export function scoreClass(score: number): 'good' | 'medium' | 'poor' {
  if (score >= 8) return 'good'
  if (score >= 6) return 'medium'
  return 'poor'
}
