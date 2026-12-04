<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElLoading, ElMessage, ElMessageBox } from 'element-plus'
import {
  finishInterview,
  streamInterviewAdvance,
  InterviewStreamError,
} from '@/api/modules/interview'
import {
  clearInterviewSession,
  difficultyLabel,
  loadInterviewSession,
  nowTime,
  saveInterviewSession,
  type InterviewChatMessage,
  type InterviewCurrent,
  type InterviewLocalSession,
} from './session'

/**
 * AI 模拟面试进行中（需求 §3.8.2 修订；04 §4.7 P-I03/P-I04）：
 * 固定开场白自我介绍（不计题数）→ 按作答上下文逐题主问题动态抽取 →
 * 每题主问题 0~2 轮追问（不计题数）→ 全部答完后「统一评分」生成报告。
 * 面试过程中不显示得分；本轮作答倒计时 5 分钟，到时自动提交。
 * 会话进度本地持久化（D16），再次进入弹「继续上次的面试？」。
 * 语音播报（TTS，默认开）与语音输入（STT，不支持时降级模拟）。
 */
const router = useRouter()

const session = ref<InterviewLocalSession | null>(null)
const inputText = ref('')
const processing = ref(false)
const finishing = ref(false)
const online = ref(typeof navigator !== 'undefined' ? navigator.onLine : true)

/** SSE 阶段：analyzing = AI 面试官思考中（抽题/追问决策） */
const phase = ref<'idle' | 'analyzing'>('idle')

const resumeVisible = ref(false)
const sidebarCollapsed = ref(false)
const recording = ref(false)
const messagesEl = ref<HTMLElement | null>(null)

/** 单轮作答超时（秒，固定 5 分钟） */
const ANSWER_TIMEOUT_SECONDS = 300

let timerInterval: ReturnType<typeof setInterval> | null = null
let lastAutoSave = 0
let recognition: {
  start: () => void
  stop: () => void
} | null = null

// ---------- 派生展示 ----------

const total = computed(() => session.value?.count ?? 0)
const answeredCount = computed(() => session.value?.answers.length ?? 0)
const followupCount = computed(() => session.value?.followupCount ?? 0)
const progressPercent = computed(() =>
  total.value > 0 ? Math.min(100, Math.round((answeredCount.value / total.value) * 100)) : 0,
)

/** 本轮倒计时（当前作答轮已用 / 上限） */
const roundText = computed(() => {
  const s = session.value
  if (!s) return '00:00 / 05:00'
  return `${formatTime(s.seconds - s.roundStartSeconds)} / 05:00`
})

/** 累计用时 HH:MM:SS */
const elapsedText = computed(() => formatHms(session.value?.seconds ?? 0))

/** 输入区占位（含本轮剩余时间） */
const placeholderText = computed(() => {
  if (recording.value) return '正在聆听，请说话…（说完点击麦克风结束，识别文字实时上屏）'
  if (!session.value?.current) return '面试已结束，可点击「结束面试」生成报告'
  const left = ANSWER_TIMEOUT_SECONDS - (session.value.seconds - session.value.roundStartSeconds)
  const hint = left > 0 ? ` · 本轮剩余 ${formatTime(left)}` : ' · 本轮时间已到，将自动提交'
  return `输入你的回答，Enter 发送，Shift+Enter 换行${hint}`
})

const questionListItems = computed(() => {
  const s = session.value
  if (!s) return []
  const items: {
    key: string
    char: string
    label: string
    status: 'current' | 'answered' | 'pending'
  }[] = []
  items.push({
    key: 'intro',
    char: '开',
    label: s.introContent,
    status:
      s.current?.kind === 'intro'
        ? 'current'
        : s.introAnswer
          ? 'answered'
          : 'pending',
  })
  for (const q of s.questions) {
    const isCurrent = !!s.current && s.current.kind !== 'intro' && s.current.order === q.order
    const answered = s.answers.some((a) => a.order === q.order)
    items.push({
      key: `q${q.order}`,
      char: String(q.order),
      label: q.content,
      status: isCurrent ? 'current' : answered ? 'answered' : 'pending',
    })
  }
  return items
})

function formatTime(seconds: number): string {
  const total = Math.max(0, Math.floor(seconds))
  const m = Math.floor(total / 60)
    .toString()
    .padStart(2, '0')
  const s = (total % 60).toString().padStart(2, '0')
  return `${m}:${s}`
}

function formatHms(seconds: number): string {
  const total = Math.max(0, Math.floor(seconds))
  const h = Math.floor(total / 3600).toString().padStart(2, '0')
  const m = Math.floor((total % 3600) / 60).toString().padStart(2, '0')
  const s = (total % 60).toString().padStart(2, '0')
  return `${h}:${m}:${s}`
}

/** 消息环节标签 */
function messageTag(message: InterviewChatMessage): { text: string; cls: string } | null {
  if (message.kind === 'intro') return { text: '开场 · 不计题数', cls: 'tag-intro' }
  if (message.kind === 'question' && message.order) {
    return { text: `第${message.order}题`, cls: 'tag-question' }
  }
  if (message.kind === 'followup') return { text: '追问 · 不计题数', cls: 'tag-followup' }
  return null
}

// ---------- 本地会话 ----------

function persist(): void {
  if (session.value) saveInterviewSession(session.value)
}

function pushMessage(message: Omit<InterviewChatMessage, 'id' | 'time'>): InterviewChatMessage {
  const full: InterviewChatMessage = {
    id: `msg_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
    time: nowTime(),
    ...message,
  }
  session.value?.messages.push(full)
  persist()
  void scrollToBottom()
  // AI 消息默认自动朗读（语音播报默认开）
  if (full.role === 'ai' && full.content) {
    speak(full.content)
  }
  return full
}

async function scrollToBottom(): Promise<void> {
  await nextTick()
  messagesEl.value?.scrollTo({ top: messagesEl.value.scrollHeight, behavior: 'smooth' })
}

/** 新会话初始化：固定开场白（不计题数）+ 进入 intro 待作答 */
function initFreshChat(): void {
  const s = session.value
  if (!s || s.messages.length > 0) return
  pushMessage({ role: 'ai', kind: 'intro', content: s.introContent })
  s.current = { kind: 'intro' }
  s.roundStartSeconds = s.seconds
  persist()
  startTimer()
}

// ---------- 计时 ----------

function startTimer(): void {
  if (timerInterval) return
  timerInterval = setInterval(() => {
    const s = session.value
    if (!s) return
    s.seconds += 1
    const now = Date.now()
    if (now - lastAutoSave > 5000) {
      lastAutoSave = now
      persist()
    }
    // 本轮 5 分钟到时自动提交（空作答服务端直接按未作答处理）
    const used = s.seconds - s.roundStartSeconds
    if (
      s.current &&
      used >= ANSWER_TIMEOUT_SECONDS &&
      !processing.value &&
      !finishing.value
    ) {
      ElMessage.warning('本轮作答时间到，已自动提交')
      void sendAnswer(true)
    }
  }, 1000)
}

function stopTimer(): void {
  if (timerInterval) {
    clearInterval(timerInterval)
    timerInterval = null
  }
}

// ---------- 作答与推进（SSE） ----------

/** 本轮作答回填本地状态（展示/统计用；服务端已在 advance 时同步保存） */
function recordAnswer(current: InterviewCurrent, text: string, durationSeconds: number): void {
  const s = session.value
  if (!s) return
  if (current.kind === 'intro') {
    s.introAnswer = { studentAnswer: text, durationSeconds }
  } else if (current.kind === 'question') {
    if (current.order && !s.answers.some((a) => a.order === current.order)) {
      s.answers.push({ order: current.order, studentAnswer: text, durationSeconds })
    }
  } else if (current.kind === 'followup' && current.order) {
    const rounds = s.followupRounds[current.order]
    const last = rounds?.[rounds.length - 1]
    if (last && !last.answer) {
      last.answer = text
      last.durationSeconds = durationSeconds
    }
  }
}

async function sendAnswer(allowEmpty = false): Promise<void> {
  const s = session.value
  if (!s || processing.value || finishing.value || !s.current) return
  const text = inputText.value.trim()
  if (!text && !allowEmpty) {
    ElMessage.warning('请输入你的回答')
    return
  }

  const current = { ...s.current }
  const durationSeconds = Math.max(1, s.seconds - s.roundStartSeconds)

  pushMessage({ role: 'user', kind: 'answer', content: text || '（未作答）' })
  inputText.value = ''
  processing.value = true
  phase.value = 'analyzing'

  let handled = false
  try {
    await streamInterviewAdvance(
      s.sessionId,
      {
        role: current.kind,
        ...(current.kind === 'intro' ? {} : { order: current.order }),
        studentAnswer: text,
        durationSeconds,
      },
      {
        onStatus: (p) => {
          phase.value = p
        },
        onQuestion: (question) => {
          recordAnswer(current, text, durationSeconds)
          pushMessage({
            role: 'ai',
            kind: 'question',
            content: question.content,
            order: question.order,
          })
          s.questions.push({
            order: question.order,
            content: question.content,
            source: question.source,
          })
          s.current = { kind: 'question', order: question.order }
          s.roundStartSeconds = s.seconds
          handled = true
          persist()
        },
        onFollowup: (followup) => {
          recordAnswer(current, text, durationSeconds)
          pushMessage({
            role: 'ai',
            kind: 'followup',
            content: followup.content,
            order: current.order,
          })
          if (current.order) {
            const rounds = s.followupRounds[current.order] ?? []
            rounds.push({ content: followup.content })
            s.followupRounds[current.order] = rounds
          }
          s.followupCount += 1
          s.current = { kind: 'followup', order: current.order }
          s.roundStartSeconds = s.seconds
          handled = true
          persist()
        },
        onDone: (message) => {
          recordAnswer(current, text, durationSeconds)
          pushMessage({ role: 'ai', kind: 'notice', content: message })
          s.current = null
          handled = true
          persist()
          setTimeout(() => {
            void confirmViewReport()
          }, 1000)
        },
      },
    )
    if (!handled) {
      throw new Error('推进事件缺失')
    }
  } catch (error) {
    if (error instanceof InterviewStreamError && error.code === 20008) {
      ElMessageBox.alert('面试会话已过期，请重新发起面试', '提示', { confirmButtonText: '返回配置' })
        .then(() => {
          clearInterviewSession()
          void router.replace('/interview/config')
        })
        .catch(() => undefined)
      return
    }
    const message = error instanceof Error ? error.message : '推进失败，请稍后重试'
    ElMessage.error(`${message}（本题作答已同步服务端，可稍后重试或结束面试生成报告）`)
    // 撤回本轮用户消息并还原输入（相同作答重试服务端幂等）
    const last = s.messages[s.messages.length - 1]
    if (last?.role === 'user') {
      s.messages.pop()
      persist()
    }
    inputText.value = text
  } finally {
    processing.value = false
    phase.value = 'idle'
  }
}

async function confirmViewReport(): Promise<void> {
  if (!session.value) return
  try {
    await ElMessageBox.confirm('面试已完成，是否查看面试报告？', '提示', {
      confirmButtonText: '查看报告',
      cancelButtonText: '留在本页',
      type: 'success',
    })
    await finishAndGoReport()
  } catch {
    /* 留在本页：可点「结束面试」再次触发 */
  }
}

// ---------- 结束 / 退出 ----------

async function finishAndGoReport(): Promise<void> {
  const s = session.value
  if (!s || finishing.value) return
  if (s.questions.length === 0) {
    // 尚未出主问题（仅答了开场白）：无法生成报告，按退出处理
    clearInterviewSession()
    stopTimer()
    void router.replace('/interview/config')
    return
  }
  finishing.value = true
  // 统一评分 + 报告生成需数秒到数分钟（含服务端重试），全屏加载反馈
  const loading = ElLoading.service({
    fullscreen: true,
    text: '面试已结束，AI 正在统一评分并生成评估报告...',
    background: 'rgba(0, 0, 0, 0.7)',
  })
  try {
    // 20010（AI 不可用）自动再试一次，仍失败才提示手动重试（temp 保留可反复 finish）
    let result: { reportId: number; overallScore: number } | null = null
    let lastError: { code?: number } | null = null
    for (let attempt = 1; attempt <= 2 && !result; attempt++) {
      try {
        result = await finishInterview(s.sessionId)
      } catch (error) {
        lastError = error as { code?: number }
        if (lastError.code !== 20010) break
      }
    }
    if (result) {
      clearInterviewSession()
      stopTimer()
      void router.push(`/interview/report?id=${result.reportId}`)
      return
    }
    const code = lastError?.code
    if (code === 20008) {
      ElMessageBox.alert('面试会话已过期，无法生成报告', '提示', { confirmButtonText: '返回配置' })
        .then(() => {
          clearInterviewSession()
          void router.replace('/interview/config')
        })
        .catch(() => undefined)
      return
    }
    if (code === 10000) {
      ElMessage.warning('尚未开始正式面试，无法生成报告')
      return
    }
    if (code === 20010) {
      ElMessageBox.alert('AI 服务暂时不可用，面试进度已保留，请稍后点击「结束面试」重试。', '生成报告失败', {
        confirmButtonText: '知道了',
      }).catch(() => undefined)
      return
    }
    // 超时/网络未知错误：服务端可能仍在生成，给出可操作提示（temp 保留可重试）
    ElMessageBox.alert(
      '报告生成等待超时。若稍后「结束面试」提示会话已过期，说明报告已生成，可到面试记录查看。',
      '提示',
      { confirmButtonText: '知道了' },
    ).catch(() => undefined)
  } finally {
    loading.close()
    finishing.value = false
  }
}

function endInterview(): void {
  const hasQuestions = (session.value?.questions.length ?? 0) > 0
  ElMessageBox.confirm(
    hasQuestions
      ? '确定要结束面试吗？未作答题将按 0 分记录，服务端将统一评分并生成面试报告。'
      : '尚未出正式面试题（仅完成开场白），退出将不生成报告。确定退出吗？',
    '结束面试',
    {
      confirmButtonText: hasQuestions ? '结束面试' : '退出',
      cancelButtonText: hasQuestions ? '继续作答' : '继续面试',
      type: 'warning',
    },
  )
    .then(() => {
      if (hasQuestions) {
        void finishAndGoReport()
      } else {
        clearInterviewSession()
        stopTimer()
        void router.replace('/interview/config')
      }
    })
    .catch(() => undefined)
}

function exitInterview(): void {
  ElMessageBox.confirm('退出后面试进度将保存在本地，可稍后继续。确定退出吗？', '退出面试', {
    confirmButtonText: '退出',
    cancelButtonText: '继续面试',
    type: 'warning',
  })
    .then(() => {
      persist()
      stopTimer()
      void router.push('/interview/config')
    })
    .catch(() => undefined)
}

// ---------- 恢复弹窗 ----------

function resumeInterview(): void {
  resumeVisible.value = false
  startTimer()
  void scrollToBottom()
  const s = session.value
  if (s && !s.current && s.questions.length > 0) {
    setTimeout(() => {
      void confirmViewReport()
    }, 600)
  }
}

function restartInterview(): void {
  clearInterviewSession()
  stopTimer()
  void router.replace('/interview/config')
}

// ---------- 语音播报（TTS） ----------

function speak(text: string): void {
  const s = session.value
  if (!s?.ttsEnabled || !text) return
  if (typeof window === 'undefined' || !('speechSynthesis' in window)) {
    ElMessage.info('您的浏览器不支持语音播报')
    return
  }
  window.speechSynthesis.cancel()
  const utterance = new SpeechSynthesisUtterance(text)
  utterance.lang = 'zh-CN'
  utterance.rate = 1
  window.speechSynthesis.speak(utterance)
}

function replaySpeak(text: string): void {
  speak(text)
}

function toggleTts(): void {
  const s = session.value
  if (!s) return
  s.ttsEnabled = !s.ttsEnabled
  persist()
  if (!s.ttsEnabled && typeof window !== 'undefined' && 'speechSynthesis' in window) {
    window.speechSynthesis.cancel()
  }
  ElMessage.info(s.ttsEnabled ? '语音播报已开启' : '语音播报已关闭')
}

// ---------- 语音输入（STT） ----------

const SIMULATED_TEXTS = [
  '我认为这个问题的关键在于先理清需求边界，再选择合适的技术方案，并在实现中做好监控与兜底。',
  '我的做法是先定位瓶颈：看监控指标与链路追踪，再针对性优化热点路径，最后用压测验证效果。',
  '我会从可行性、成本和可维护性三个角度评估，先给出最小可用方案，再逐步迭代完善。',
]

// 语音识别缓冲：输入框实时内容 = base（开始录音时已有文本）+ final（已确认）+ interim（识别中）
let sttBase = ''
let sttFinal = ''
let sttInterim = ''

/** 按错误码给出可操作提示（Chrome 内置语音服务在国内常态 network 失败 → 指引 Edge） */
const STT_ERROR_HINTS: Record<string, string> = {
  'not-allowed': '未获得麦克风权限，请在浏览器地址栏允许麦克风后重试',
  'service-not-allowed': '语音服务被浏览器拒绝，请重试',
  network: '语音服务连接失败：Chrome 内置语音识别在国内不可用，建议改用 Edge 浏览器',
  'no-speech': '未检测到说话声音，请靠近麦克风重试',
  'audio-capture': '未检测到麦克风设备，请检查设备后重试',
}

function resetSttBuffers(): void {
  sttBase = inputText.value
  sttFinal = ''
  sttInterim = ''
}

function toggleVoice(): void {
  if (recording.value) {
    recording.value = false
    try {
      recognition?.stop()
    } catch {
      /* 忽略 */
    }
    return
  }

  const SpeechRecognition =
    typeof window !== 'undefined'
      ? (window as unknown as { SpeechRecognition?: unknown; webkitSpeechRecognition?: unknown })
          .SpeechRecognition ||
        (window as unknown as { webkitSpeechRecognition?: unknown }).webkitSpeechRecognition
      : undefined

  if (SpeechRecognition && !recognition) {
    const Ctor = SpeechRecognition as new () => {
      lang: string
      continuous: boolean
      interimResults: boolean
      start: () => void
      stop: () => void
      onresult: ((event: {
        resultIndex: number
        results: ArrayLike<ArrayLike<{ transcript: string }> & { isFinal: boolean }>
      }) => void) | null
      onend: (() => void) | null
      onerror: ((event: { error?: string }) => void) | null
    }
    const recog = new Ctor()
    recog.lang = 'zh-CN'
    recog.continuous = true
    recog.interimResults = true
    recog.onresult = (event) => {
      // 全量遍历累计结果：final 已确认 + interim 识别中 → 边说边出字实时上屏
      let finalPart = ''
      let interimPart = ''
      for (let i = 0; i < event.results.length; i++) {
        const item = event.results[i]
        if (item.isFinal) {
          finalPart += item[0].transcript
        } else {
          interimPart += item[0].transcript
        }
      }
      sttFinal = finalPart
      sttInterim = interimPart
      inputText.value = sttBase + sttFinal + sttInterim
    }
    recog.onend = () => {
      // 未转 final 的识别中文本一并保留（宁多勿丢，用户可自行删改）
      inputText.value = sttBase + sttFinal + sttInterim
      if (recording.value) recording.value = false
    }
    recog.onerror = (event) => {
      recording.value = false
      const error = event.error ?? ''
      if (error === 'aborted') return
      ElMessage.warning(STT_ERROR_HINTS[error] || `语音识别出错（${error}），请重试`)
    }
    recognition = recog
  }

  if (recognition) {
    resetSttBuffers()
    recording.value = true
    try {
      recognition.start()
    } catch {
      recording.value = false
      ElMessage.error('语音识别启动失败，请稍后重试')
    }
    return
  }

  // 降级：模拟识别并提示（需求 3.8.2）
  recording.value = true
  ElMessage.info('当前浏览器不支持语音输入，将模拟识别')
  setTimeout(() => {
    if (!recording.value) return
    recording.value = false
    inputText.value = SIMULATED_TEXTS[Math.floor(Math.random() * SIMULATED_TEXTS.length)]
    ElMessage.success('语音识别完成（模拟）')
  }, 2000)
}

// ---------- 其它交互 ----------

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault()
    void sendAnswer()
  }
}

function onInput(event: Event): void {
  const el = event.target as HTMLTextAreaElement
  el.style.height = 'auto'
  el.style.height = `${Math.min(el.scrollHeight, 140)}px`
}

function scrollToQuestion(key: string): void {
  const target = document.querySelector(`[data-question-key="${key}"]`)
  target?.scrollIntoView({ behavior: 'smooth', block: 'center' })
}

function updateNetwork(): void {
  online.value = navigator.onLine
}

function onBeforeUnload(): void {
  persist()
}

// ---------- 生命周期 ----------

onMounted(() => {
  const loaded = loadInterviewSession()
  if (!loaded) {
    void router.replace('/interview/config')
    return
  }
  session.value = loaded

  if (loaded.messages.length === 0) {
    initFreshChat()
  } else {
    resumeVisible.value = true
  }

  window.addEventListener('online', updateNetwork)
  window.addEventListener('offline', updateNetwork)
  window.addEventListener('beforeunload', onBeforeUnload)
  void scrollToBottom()
})

onBeforeUnmount(() => {
  stopTimer()
  persist()
  if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
    window.speechSynthesis.cancel()
  }
  try {
    recognition?.stop()
  } catch {
    /* 忽略 */
  }
  window.removeEventListener('online', updateNetwork)
  window.removeEventListener('offline', updateNetwork)
  window.removeEventListener('beforeunload', onBeforeUnload)
})
</script>

<template>
  <div class="interview-layout" v-if="session">
    <!-- ==================== 主区域 ==================== -->
    <div class="interview-main">
      <!-- 顶部（紫色渐变卡） -->
      <div class="interview-header">
        <div class="header-top">
          <div class="header-left">
            <div class="back-btn" @click="exitInterview">
              <span>←</span>
              <span>退出面试</span>
            </div>
            <div class="interview-info">
              <h2>AI模拟面试</h2>
              <p>{{ session.subjectName }} · {{ difficultyLabel(session.difficulty) }}难度</p>
            </div>
          </div>
          <div class="header-right">
            <div class="header-status-badge" :class="online ? 'online' : 'offline'">
              <span class="status-dot"></span>
              <span>{{ online ? '在线' : '离线' }}</span>
            </div>
            <div class="round-timer" title="本轮作答倒计时（固定5分钟）">
              <span>⏱️</span>
              <span class="round-time">本轮 {{ roundText }}</span>
            </div>
            <div class="answered-chip">已答 {{ answeredCount }}/{{ total }}</div>
            <div
              class="voice-toggle"
              :class="{ off: !session.ttsEnabled }"
              title="语音播报开关"
              @click="toggleTts"
            >
              <span>{{ session.ttsEnabled ? '🔊' : '🔇' }}</span>
              <span>语音播报</span>
              <div class="toggle-dot"></div>
            </div>
            <button class="end-btn" :disabled="finishing" @click="endInterview">结束面试</button>
          </div>
        </div>

        <!-- 进度行 -->
        <div class="progress-row">
          <div class="progress-block">
            <span class="progress-label">已答主问题</span>
            <span class="progress-value">{{ answeredCount }}/{{ total }}</span>
            <div class="progress-bar-track">
              <div class="progress-bar-fill" :style="{ width: progressPercent + '%' }"></div>
            </div>
          </div>
          <div class="progress-stat">追问 <strong>{{ followupCount }}</strong> 次</div>
          <div class="progress-stat">已用时间 <strong>{{ elapsedText }}</strong></div>
          <span class="difficulty-tag" :class="{
            easy: session.difficulty === 1,
            medium: session.difficulty === 2,
            hard: session.difficulty === 3,
          }">{{ difficultyLabel(session.difficulty) }}</span>
        </div>
      </div>

      <!-- 对话区域 -->
      <div class="chat-container">
        <div ref="messagesEl" class="chat-messages">
          <div
            v-for="message in session.messages"
            :key="message.id"
            class="chat-message"
            :class="message.role"
            :data-question-key="message.kind === 'question' || message.kind === 'followup'
              ? `q${message.order}` : message.kind === 'intro' ? 'intro' : ''"
          >
            <div class="message-avatar">{{ message.role === 'ai' ? '🤖' : '我' }}</div>
            <div class="message-content">
              <div class="message-bubble">
                <div class="bubble-head">
                  <span class="speaker">{{ message.role === 'ai' ? 'AI面试官' : '我' }}</span>
                  <span class="message-time">{{ message.time }}</span>
                  <button
                    v-if="message.role === 'ai'"
                    class="speak-btn"
                    title="朗读"
                    @click="replaySpeak(message.content)"
                  >🔊</button>
                </div>
                <div class="bubble-body">
                  <span
                    v-if="message.role === 'ai' && messageTag(message)"
                    class="msg-tag"
                    :class="messageTag(message)!.cls"
                  >{{ messageTag(message)!.text }}</span>
                  <span class="bubble-text">{{ message.content }}</span>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- AI 思考中 -->
        <div v-if="phase === 'analyzing'" class="thinking-indicator">
          <div class="typing-dots">
            <span></span><span></span><span></span>
          </div>
          <span>AI面试官正在思考...</span>
        </div>

        <!-- 输入区域 -->
        <div class="chat-input" :class="{ 'recording-active': recording }">
          <div class="input-wrapper">
            <textarea
              ref="inputEl"
              v-model="inputText"
              :placeholder="placeholderText"
              rows="1"
              :disabled="processing || finishing || !session.current"
              @keydown="onKeydown"
              @input="onInput"
            ></textarea>
          </div>
          <button
            class="voice-btn"
            :class="{ recording }"
            title="语音输入"
            :disabled="processing || finishing || !session.current"
            @click="toggleVoice"
          >{{ recording ? '🔴' : '🎤' }}</button>
          <button
            class="send-btn"
            :disabled="processing || finishing || !session.current || !inputText.trim()"
            title="发送"
            @click="sendAnswer()"
          >➤</button>
        </div>
      </div>
    </div>

    <!-- ==================== 侧边栏 ==================== -->
    <div class="interview-sidebar">
      <!-- 面试题目 -->
      <div class="sidebar-panel">
        <div class="sidebar-panel-header">
          <span>📋 面试题目</span>
          <button class="toggle-btn" @click="sidebarCollapsed = !sidebarCollapsed">
            {{ sidebarCollapsed ? '▸' : '▾' }}
          </button>
        </div>
        <div v-if="!sidebarCollapsed" class="sidebar-panel-body">
          <div class="question-list">
            <div
              v-for="item in questionListItems"
              :key="item.key"
              class="question-list-item"
              :class="item.status"
              @click="scrollToQuestion(item.key)"
            >
              <span class="q-number">{{ item.char }}</span>
              <span class="q-text">{{ item.label }}</span>
              <span
                class="q-status"
                :class="item.status"
              >{{ item.status === 'current' ? '作答中' : item.status === 'answered' ? '已作答' : '待作答' }}</span>
            </div>
          </div>
        </div>
      </div>

      <!-- 面试统计 -->
      <div class="sidebar-panel">
        <div class="sidebar-panel-header">
          <span>📊 面试统计</span>
          <span class="sidebar-live">实时</span>
        </div>
        <div class="stat-rows">
          <div class="stat-row">
            <span class="stat-label">已答主问题</span>
            <span class="stat-value">{{ answeredCount }} 题</span>
          </div>
          <div class="stat-row">
            <span class="stat-label">目标题数</span>
            <span class="stat-value">{{ total }} 题</span>
          </div>
          <div class="stat-row">
            <span class="stat-label">追问次数</span>
            <span class="stat-value">{{ followupCount }} 次</span>
          </div>
          <div class="stat-row">
            <span class="stat-label">用时</span>
            <span class="stat-value mono">{{ elapsedText }}</span>
          </div>
        </div>
        <div class="stat-footnote">面试过程中不显示得分，结束面试后统一评分并生成报告。</div>
      </div>
    </div>

    <!-- ==================== 恢复面试弹窗 ==================== -->
    <div v-if="resumeVisible" class="resume-overlay">
      <div class="resume-card">
        <div class="icon">🔄</div>
        <h3>检测到未完成的面试</h3>
        <p>是否继续上次的面试？</p>
        <div class="resume-detail">
          已完成 {{ answeredCount }}/{{ total }} 题 · 用时 {{ elapsedText }}
        </div>
        <div class="resume-actions">
          <button class="btn-continue" @click="resumeInterview">继续</button>
          <button class="btn-restart" @click="restartInterview">重新开始</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* ========== 终端驾驶舱 · 全屏沉浸（复古未来分区） ========== */
.interview-layout {
  --cp-bg: #0a0f11;
  --cp-panel: rgba(13, 19, 21, 0.94);
  --cp-line: rgba(53, 224, 143, 0.3);
  --cp-green: #35e08f;
  --cp-amber: #ffb454;
  --cp-red: #ff5f45;
  --cp-red-brand: #f05a3c;
  --cp-text: #cfdcd6;
  --cp-dim: #77877f;
  --cp-mono: 'Cascadia Mono', 'SF Mono', Consolas, 'Courier New', monospace;
  position: fixed;
  inset: 0;
  z-index: 2000;
  display: flex;
  gap: 16px;
  max-width: 1280px;
  margin: 0 auto;
  padding: 16px 20px;
  background:
    linear-gradient(rgba(53, 224, 143, 0.045) 1px, transparent 1px),
    linear-gradient(90deg, rgba(53, 224, 143, 0.045) 1px, transparent 1px),
    radial-gradient(ellipse at 50% -10%, rgba(53, 224, 143, 0.08), transparent 55%),
    var(--cp-bg);
  background-size: 34px 34px, 34px 34px, 100% 100%, auto;
  overflow: auto;
  font-family: inherit;
  color: var(--cp-text);
}
.interview-layout::after {
  /* CRT 扫描线（fixed 覆层，不挡交互） */
  content: '';
  position: fixed;
  inset: 0;
  pointer-events: none;
  z-index: 60;
  background: repeating-linear-gradient(0deg, rgba(0, 0, 0, 0.12) 0 1px, transparent 1px 3px);
}

.interview-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  gap: 14px;
}

/* ========== 顶部 HUD 条 ========== */
.interview-header {
  padding: 16px 22px;
  background: linear-gradient(180deg, #121b1e, #0e1517);
  border: 1px solid var(--cp-line);
  border-top: 2px solid rgba(53, 224, 143, 0.75);
  border-radius: 2px;
  position: relative;
  flex-shrink: 0;
  color: #d7e5de;
  box-shadow:
    0 14px 40px rgba(0, 0, 0, 0.45),
    inset 0 0 44px rgba(53, 224, 143, 0.05);
  animation: cp-boot 0.45s ease both;
}
.interview-header::before,
.interview-header::after {
  content: '';
  position: absolute;
  width: 14px;
  height: 14px;
  border: 2px solid var(--cp-green);
  pointer-events: none;
}
.interview-header::before {
  top: -2px;
  left: -2px;
  border-right: none;
  border-bottom: none;
}
.interview-header::after {
  bottom: -2px;
  right: -2px;
  border-left: none;
  border-top: none;
}
.header-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}
.header-left {
  display: flex;
  align-items: center;
  gap: 16px;
}
.back-btn {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 7px 14px;
  background: transparent;
  border: 1px solid rgba(53, 224, 143, 0.45);
  border-radius: 2px;
  color: var(--cp-green);
  font-size: 13px;
  font-family: var(--cp-mono);
  letter-spacing: 0.1em;
  cursor: pointer;
  transition: background 0.2s;
}
.back-btn:hover {
  background: rgba(53, 224, 143, 0.12);
}
.interview-info h2 {
  margin: 0 0 3px;
  font-size: 17px;
  font-weight: 700;
  font-family: var(--cp-mono);
  letter-spacing: 0.1em;
  color: #eef5f1;
}
.interview-info p {
  margin: 0;
  font-size: 12px;
  color: var(--cp-dim);
  letter-spacing: 0.08em;
}
.interview-info p::after {
  content: '_';
  margin-left: 6px;
  color: var(--cp-green);
  animation: cp-blink 1.1s step-end infinite;
}
.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.header-status-badge {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 2px;
  font-size: 12px;
  font-family: var(--cp-mono);
  letter-spacing: 0.1em;
  background: rgba(53, 224, 143, 0.06);
  border: 1px solid rgba(53, 224, 143, 0.3);
  color: #cfe0d8;
}
.header-status-badge.online .status-dot {
  background: var(--cp-green);
  box-shadow: 0 0 10px rgba(53, 224, 143, 0.9);
  animation: cp-blink 1.6s ease-in-out infinite;
}
.header-status-badge.offline .status-dot {
  background: var(--cp-red);
  box-shadow: 0 0 10px rgba(255, 95, 69, 0.9);
}
.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.round-timer {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 2px;
  background: rgba(255, 180, 84, 0.07);
  border: 1px solid rgba(255, 180, 84, 0.4);
  font-size: 13px;
}
.round-time {
  font-family: var(--cp-mono);
  font-weight: 600;
  color: var(--cp-amber);
  text-shadow: 0 0 12px rgba(255, 180, 84, 0.55);
  letter-spacing: 0.06em;
}
.answered-chip {
  padding: 5px 14px;
  border-radius: 2px;
  background: rgba(53, 224, 143, 0.06);
  border: 1px solid rgba(53, 224, 143, 0.3);
  font-size: 13px;
  font-weight: 600;
  font-family: var(--cp-mono);
  color: var(--cp-green);
}
.voice-toggle {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 2px;
  background: rgba(53, 224, 143, 0.06);
  border: 1px solid rgba(53, 224, 143, 0.3);
  color: #cfe0d8;
  font-size: 13px;
  font-family: var(--cp-mono);
  cursor: pointer;
  user-select: none;
}
.voice-toggle.off {
  opacity: 0.55;
}
.voice-toggle .toggle-dot {
  width: 20px;
  height: 12px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.2);
  position: relative;
  transition: background 0.3s;
}
.voice-toggle .toggle-dot::after {
  content: '';
  position: absolute;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #0a0f11;
  top: 1px;
  left: 1px;
  transition: transform 0.3s;
}
.voice-toggle:not(.off) .toggle-dot {
  background: var(--cp-green);
  box-shadow: 0 0 8px rgba(53, 224, 143, 0.6);
}
.voice-toggle:not(.off) .toggle-dot::after {
  transform: translateX(8px);
}
.end-btn {
  padding: 9px 20px;
  background: transparent;
  border: 1px solid var(--cp-red);
  border-radius: 2px;
  color: var(--cp-red);
  font-size: 13px;
  font-weight: 600;
  font-family: var(--cp-mono);
  letter-spacing: 0.18em;
  cursor: pointer;
  transition: all 0.2s;
}
.end-btn:hover:not(:disabled) {
  background: rgba(255, 95, 69, 0.14);
  box-shadow: 0 0 18px rgba(255, 95, 69, 0.4);
}
.end-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

/* 进度行 */
.progress-row {
  display: flex;
  align-items: center;
  gap: 20px;
  margin-top: 14px;
  padding-top: 13px;
  border-top: 1px solid rgba(53, 224, 143, 0.22);
  flex-wrap: wrap;
  font-size: 13px;
}
.progress-block {
  display: flex;
  align-items: center;
  gap: 10px;
  flex: 1;
  min-width: 220px;
}
.progress-label {
  color: var(--cp-dim);
  letter-spacing: 0.08em;
}
.progress-value {
  font-weight: 700;
  font-family: var(--cp-mono);
  color: var(--cp-green);
  text-shadow: 0 0 10px rgba(53, 224, 143, 0.45);
}
.progress-bar-track {
  flex: 1;
  max-width: 260px;
  height: 8px;
  background: rgba(255, 255, 255, 0.07);
  border: 1px solid rgba(53, 224, 143, 0.28);
  border-radius: 2px;
  overflow: hidden;
}
.progress-bar-fill {
  height: 100%;
  background: linear-gradient(90deg, #2bbd76, #35e08f);
  border-radius: 1px;
  box-shadow: 0 0 10px rgba(53, 224, 143, 0.65);
  transition: width 0.5s ease;
}
.progress-stat {
  color: var(--cp-dim);
}
.progress-stat strong {
  font-weight: 700;
  font-family: var(--cp-mono);
  color: #eef5f1;
}
.difficulty-tag {
  padding: 3px 12px;
  border-radius: 2px;
  font-size: 12px;
  font-weight: 600;
  font-family: var(--cp-mono);
  letter-spacing: 0.08em;
  border: 1px solid transparent;
}
.difficulty-tag.easy {
  background: rgba(53, 224, 143, 0.12);
  color: var(--cp-green);
  border-color: rgba(53, 224, 143, 0.45);
}
.difficulty-tag.medium {
  background: rgba(255, 180, 84, 0.12);
  color: var(--cp-amber);
  border-color: rgba(255, 180, 84, 0.45);
}
.difficulty-tag.hard {
  background: rgba(255, 95, 69, 0.14);
  color: var(--cp-red);
  border-color: rgba(255, 95, 69, 0.45);
}

/* ========== 对话区域（COMMS 面板） ========== */
.chat-container {
  flex: 1;
  min-height: 0;
  background: var(--cp-panel);
  border: 1px solid var(--cp-line);
  border-radius: 2px;
  padding: 22px 24px;
  display: flex;
  flex-direction: column;
  box-shadow:
    0 12px 36px rgba(0, 0, 0, 0.4),
    inset 0 0 50px rgba(53, 224, 143, 0.03);
  animation: cp-boot 0.45s 0.08s ease both;
}
.chat-container::before {
  content: 'COMMS CHANNEL // 对话频道';
  flex-shrink: 0;
  margin: -22px -24px 16px;
  padding: 9px 24px;
  font-family: var(--cp-mono);
  font-size: 11px;
  letter-spacing: 0.26em;
  color: var(--cp-green);
  background: rgba(53, 224, 143, 0.05);
  border-bottom: 1px solid rgba(53, 224, 143, 0.25);
}
.chat-messages {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding-right: 6px;
  margin-bottom: 14px;
}
.chat-message {
  display: flex;
  gap: 12px;
  animation: fadeIn 0.3s ease;
}
.chat-message.user {
  flex-direction: row-reverse;
}
.message-avatar {
  width: 40px;
  height: 40px;
  border-radius: 2px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  flex-shrink: 0;
  color: #fff;
}
.chat-message.ai .message-avatar {
  background: rgba(53, 224, 143, 0.12);
  border: 1px solid rgba(53, 224, 143, 0.5);
  box-shadow: 0 0 14px rgba(53, 224, 143, 0.22);
}
.chat-message.user .message-avatar {
  background: rgba(255, 106, 69, 0.14);
  border: 1px solid rgba(255, 106, 69, 0.55);
  color: #ff9a80;
  font-size: 14px;
  font-weight: 600;
}
.message-content {
  max-width: 72%;
  min-width: 0;
}
.message-bubble {
  padding: 12px 16px;
  border-radius: 2px;
  font-size: 14.5px;
  line-height: 1.7;
}
.chat-message.ai .message-bubble {
  background: rgba(53, 224, 143, 0.05);
  border: 1px solid rgba(53, 224, 143, 0.3);
  border-left: 3px solid var(--cp-green);
  color: #d7e5de;
}
.chat-message.user .message-bubble {
  background: rgba(255, 106, 69, 0.13);
  border: 1px solid rgba(255, 106, 69, 0.5);
  border-right: 3px solid #ff6a45;
  color: #ffe3d9;
}
.bubble-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.chat-message.user .bubble-head {
  justify-content: flex-end;
}
.speaker {
  font-size: 12px;
  font-weight: 600;
  font-family: var(--cp-mono);
  letter-spacing: 0.14em;
  color: var(--cp-green);
}
.chat-message.user .speaker {
  color: #ff9a80;
}
.message-time {
  font-size: 11px;
  font-family: var(--cp-mono);
  color: var(--cp-dim);
}
.chat-message.user .message-time {
  color: rgba(255, 154, 128, 0.65);
}
.speak-btn {
  width: 24px;
  height: 24px;
  border-radius: 2px;
  background: transparent;
  border: 1px solid rgba(255, 255, 255, 0.18);
  color: var(--cp-dim);
  cursor: pointer;
  font-size: 11px;
  margin-left: auto;
  transition: all 0.2s;
}
.speak-btn:hover {
  border-color: var(--cp-green);
  color: var(--cp-green);
  transform: scale(1.1);
}
.bubble-body {
  white-space: pre-wrap;
  word-break: break-word;
}
.msg-tag {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 2px;
  font-size: 12px;
  font-weight: 600;
  font-family: var(--cp-mono);
  letter-spacing: 0.08em;
  margin-right: 8px;
  vertical-align: middle;
  border: 1px solid transparent;
}
.msg-tag.tag-intro,
.msg-tag.tag-question {
  background: rgba(53, 224, 143, 0.1);
  color: var(--cp-green);
  border: 1px solid rgba(53, 224, 143, 0.45);
}
.msg-tag.tag-followup {
  background: rgba(255, 180, 84, 0.1);
  color: var(--cp-amber);
  border: 1px solid rgba(255, 180, 84, 0.45);
}
.bubble-text {
  vertical-align: middle;
}

/* 思考指示器 */
.thinking-indicator {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--cp-dim);
  font-size: 13px;
  font-family: var(--cp-mono);
  letter-spacing: 0.08em;
  padding: 6px 2px 10px;
}
.typing-dots {
  display: flex;
  gap: 4px;
}
.typing-dots span {
  width: 6px;
  height: 6px;
  background: var(--cp-green);
  border-radius: 50%;
  box-shadow: 0 0 6px rgba(53, 224, 143, 0.7);
  animation: bounce 1.4s infinite ease-in-out;
}
.typing-dots span:nth-child(2) {
  animation-delay: 0.2s;
}
.typing-dots span:nth-child(3) {
  animation-delay: 0.4s;
}
@keyframes bounce {
  0%,
  80%,
  100% {
    transform: translateY(0);
  }
  40% {
    transform: translateY(-6px);
  }
}
@keyframes fadeIn {
  from {
    opacity: 0;
    transform: translateY(6px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

/* ========== 输入区域（终端） ========== */
.chat-input {
  display: flex;
  gap: 12px;
  align-items: flex-end;
  flex-shrink: 0;
  padding-top: 12px;
  border-top: 1px solid rgba(53, 224, 143, 0.22);
}
.input-wrapper {
  flex: 1;
  position: relative;
}
.input-wrapper::before {
  content: '>>';
  position: absolute;
  left: 14px;
  top: 15px;
  font-family: var(--cp-mono);
  font-weight: 700;
  font-size: 14px;
  color: var(--cp-green);
  text-shadow: 0 0 8px rgba(53, 224, 143, 0.6);
  pointer-events: none;
  z-index: 1;
}
.chat-input textarea {
  width: 100%;
  padding: 13px 16px 13px 46px;
  background: #0c1214;
  border: 1px solid rgba(53, 224, 143, 0.3);
  border-radius: 2px;
  color: #d7e5de;
  font-size: 14.5px;
  outline: none;
  transition: all 0.2s;
  resize: none;
  min-height: 48px;
  max-height: 140px;
  font-family: var(--cp-mono);
  line-height: 1.6;
  box-sizing: border-box;
  caret-color: var(--cp-green);
}
.chat-input textarea::placeholder {
  color: #5b6a63;
}
.chat-input textarea:focus {
  border-color: var(--cp-green);
  box-shadow: 0 0 0 3px rgba(53, 224, 143, 0.15), inset 0 0 24px rgba(53, 224, 143, 0.05);
}
.chat-input textarea:disabled {
  background: #0a0e10;
  cursor: not-allowed;
  color: var(--cp-dim);
}
.voice-btn {
  width: 48px;
  height: 48px;
  border-radius: 2px;
  background: #0c1214;
  border: 1px solid rgba(53, 224, 143, 0.35);
  font-size: 18px;
  cursor: pointer;
  transition: all 0.2s;
}
.voice-btn:hover:not(:disabled) {
  border-color: var(--cp-green);
  box-shadow: 0 0 12px rgba(53, 224, 143, 0.3);
}
.voice-btn.recording {
  background: rgba(255, 95, 69, 0.14);
  border-color: var(--cp-red);
  animation: pulse-recording 1.5s infinite;
}
.voice-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
@keyframes pulse-recording {
  0%,
  100% {
    box-shadow: 0 0 0 0 rgba(255, 95, 69, 0.4);
  }
  50% {
    box-shadow: 0 0 0 10px rgba(255, 95, 69, 0);
  }
}
.chat-input.recording-active textarea {
  border-color: var(--cp-red) !important;
}
.send-btn {
  width: 48px;
  height: 48px;
  border-radius: 2px;
  background: linear-gradient(180deg, #ff6a45, #e8503a);
  border: 1px solid #ff8a6a;
  color: #fff;
  font-size: 18px;
  cursor: pointer;
  transition: all 0.2s;
  box-shadow: 0 0 18px rgba(240, 90, 60, 0.35);
}
.send-btn:hover:not(:disabled) {
  transform: translateY(-2px);
  box-shadow: 0 0 26px rgba(240, 90, 60, 0.55);
}
.send-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
  transform: none;
  box-shadow: none;
}

/* ========== 侧边仪表簇 ========== */
.interview-sidebar {
  width: 300px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.sidebar-panel {
  background: var(--cp-panel);
  border: 1px solid var(--cp-line);
  border-radius: 2px;
  overflow: hidden;
  box-shadow:
    0 12px 36px rgba(0, 0, 0, 0.4),
    inset 0 0 40px rgba(53, 224, 143, 0.03);
  animation: cp-boot 0.45s 0.16s ease both;
}
.sidebar-panel + .sidebar-panel {
  animation-delay: 0.24s;
}
.sidebar-panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px;
  border-bottom: 1px solid rgba(53, 224, 143, 0.25);
  background: rgba(53, 224, 143, 0.05);
  color: #eef5f1;
  font-size: 13px;
  font-weight: 700;
  font-family: var(--cp-mono);
  letter-spacing: 0.14em;
}
.sidebar-live {
  font-size: 12px;
  font-weight: 400;
  color: var(--cp-green);
  letter-spacing: 0.1em;
}
.sidebar-live::before {
  content: '';
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--cp-green);
  margin-right: 6px;
  vertical-align: middle;
  box-shadow: 0 0 8px rgba(53, 224, 143, 0.9);
  animation: cp-blink 1.4s ease-in-out infinite;
}
.toggle-btn {
  background: none;
  border: none;
  color: var(--cp-dim);
  cursor: pointer;
  font-size: 15px;
}
.toggle-btn:hover {
  color: var(--cp-green);
}
.sidebar-panel-body {
  padding: 12px;
  max-height: 320px;
  overflow-y: auto;
}
.question-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.question-list-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 2px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  cursor: pointer;
  color: #9fb0a8;
  font-size: 13px;
  line-height: 1.45;
  transition: all 0.2s;
  background: rgba(255, 255, 255, 0.02);
}
.question-list-item:hover {
  background: rgba(53, 224, 143, 0.06);
  border-color: rgba(53, 224, 143, 0.35);
}
.question-list-item.current {
  background: rgba(53, 224, 143, 0.1);
  border-color: rgba(53, 224, 143, 0.6);
  color: #eef5f1;
  box-shadow: inset 0 0 16px rgba(53, 224, 143, 0.07);
}
.question-list-item.answered {
  color: #6d7f77;
}
.q-number {
  width: 26px;
  height: 26px;
  border-radius: 2px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
  font-family: var(--cp-mono);
  flex-shrink: 0;
  background: rgba(255, 255, 255, 0.06);
  color: #9fb0a8;
}
.question-list-item.current .q-number {
  background: var(--cp-green);
  color: #06110b;
  box-shadow: 0 0 14px rgba(53, 224, 143, 0.55);
}
.question-list-item.answered .q-number {
  background: rgba(53, 224, 143, 0.14);
  color: var(--cp-green);
}
.q-text {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.q-status {
  flex-shrink: 0;
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 2px;
  font-weight: 600;
  font-family: var(--cp-mono);
  border: 1px solid transparent;
}
.q-status.current {
  background: rgba(53, 224, 143, 0.1);
  color: var(--cp-green);
  border-color: rgba(53, 224, 143, 0.45);
}
.q-status.answered {
  background: rgba(53, 224, 143, 0.08);
  color: var(--cp-green);
  border-color: rgba(53, 224, 143, 0.3);
}
.q-status.pending {
  background: rgba(255, 255, 255, 0.04);
  color: #6d7f77;
  border-color: rgba(255, 255, 255, 0.12);
}

/* 统计面板 */
.stat-rows {
  padding: 6px 16px;
}
.stat-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px dashed rgba(255, 255, 255, 0.1);
}
.stat-row:last-child {
  border-bottom: none;
}
.stat-row .stat-label {
  font-size: 13px;
  color: var(--cp-dim);
  letter-spacing: 0.06em;
}
.stat-row .stat-value {
  font-size: 15px;
  font-weight: 700;
  font-family: var(--cp-mono);
  color: var(--cp-green);
  text-shadow: 0 0 10px rgba(53, 224, 143, 0.4);
}
.stat-row .stat-value.mono {
  font-family: var(--cp-mono);
  color: var(--cp-amber);
  text-shadow: 0 0 10px rgba(255, 180, 84, 0.4);
}
.stat-footnote {
  padding: 10px 16px 14px;
  font-size: 12px;
  line-height: 1.6;
  color: #6d7f77;
  background: rgba(0, 0, 0, 0.28);
  border-top: 1px solid rgba(53, 224, 143, 0.2);
}

/* ========== 恢复弹窗（终端风） ========== */
.resume-overlay {
  position: fixed;
  inset: 0;
  background: rgba(4, 6, 7, 0.72);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 2100;
  backdrop-filter: blur(3px);
}
.resume-card {
  background: #0e1517;
  border: 1px solid rgba(53, 224, 143, 0.45);
  border-radius: 2px;
  padding: 36px;
  max-width: 420px;
  width: 90%;
  text-align: center;
  box-shadow: 0 24px 64px rgba(0, 0, 0, 0.6), inset 0 0 44px rgba(53, 224, 143, 0.05);
  animation: fadeInUp 0.4s ease;
  position: relative;
}
.resume-card::before {
  content: 'SESSION RESTORE';
  position: absolute;
  top: -10px;
  left: 50%;
  transform: translateX(-50%);
  background: #0e1517;
  padding: 0 12px;
  font-family: var(--cp-mono);
  font-size: 11px;
  letter-spacing: 0.26em;
  color: var(--cp-green);
}
.resume-card .icon {
  font-size: 46px;
  margin-bottom: 14px;
}
.resume-card h3 {
  color: #eef5f1;
  font-family: var(--cp-mono);
  font-size: 18px;
  letter-spacing: 0.1em;
  margin: 0 0 8px;
}
.resume-card p {
  color: var(--cp-dim);
  font-size: 14px;
  margin: 0 0 8px;
}
.resume-card .resume-detail {
  font-size: 13px;
  font-family: var(--cp-mono);
  color: var(--cp-amber);
  margin-bottom: 24px;
}
.resume-card .resume-actions {
  display: flex;
  gap: 12px;
  justify-content: center;
}
.resume-card .resume-actions button {
  padding: 12px 30px;
  border-radius: 2px;
  border: none;
  font-size: 14px;
  font-family: var(--cp-mono);
  letter-spacing: 0.14em;
  cursor: pointer;
  transition: all 0.2s;
}
.resume-actions .btn-continue {
  background: linear-gradient(180deg, #ff6a45, #e8503a);
  color: #fff;
  border: 1px solid #ff8a6a;
  box-shadow: 0 0 20px rgba(240, 90, 60, 0.35);
}
.resume-actions .btn-continue:hover {
  transform: translateY(-2px);
  box-shadow: 0 0 30px rgba(240, 90, 60, 0.55);
}
.resume-actions .btn-restart {
  background: transparent;
  border: 1px solid rgba(53, 224, 143, 0.45);
  color: var(--cp-green);
}
.resume-actions .btn-restart:hover {
  background: rgba(53, 224, 143, 0.12);
}
@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(24px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}
@keyframes cp-boot {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}
@keyframes cp-blink {
  50% {
    opacity: 0;
  }
}

/* 滚动条 */
.chat-messages::-webkit-scrollbar,
.sidebar-panel-body::-webkit-scrollbar {
  width: 6px;
}
.chat-messages::-webkit-scrollbar-track,
.sidebar-panel-body::-webkit-scrollbar-track {
  background: #0a0e10;
}
.chat-messages::-webkit-scrollbar-thumb,
.sidebar-panel-body::-webkit-scrollbar-thumb {
  background: rgba(53, 224, 143, 0.35);
  border-radius: 3px;
}

/* ========== 响应式 ========== */
@media (max-width: 960px) {
  .interview-layout {
    flex-direction: column;
    padding: 10px;
    gap: 10px;
    position: absolute;
    min-height: 100%;
  }
  .interview-sidebar {
    width: 100%;
    flex-direction: row;
    flex-wrap: wrap;
  }
  .sidebar-panel {
    flex: 1;
    min-width: 0;
  }
  .message-content {
    max-width: 85%;
  }
  .header-top {
    flex-direction: column;
    align-items: stretch;
  }
  .header-right {
    justify-content: space-between;
  }
  .progress-row {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
  }
  .progress-bar-track {
    max-width: none;
  }
}

</style>
