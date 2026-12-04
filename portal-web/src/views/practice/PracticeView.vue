<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  startPractice,
  submitPractice,
  type PracticeAnswerInput,
  type PracticeQuestionCard,
  type PracticeResultItem,
  type PracticeStartParams,
  type PracticeStartResult,
} from '@/api/modules/practice'
import { redoStart } from '@/api/modules/wrongBook'

/**
 * 刷题练习页（需求 §3.5；04 §4.4 P-P01/P-P02）：
 * 进入弹出模式选择（顺序/随机，✕/Esc 返回题库）→ 答题视图（左栏进度/计时/答题卡，
 * 右栏题干/选项/简答 AI 批改/答案解析）。客观题离开当前题时提交判分（服务端重判防伪造），
 * 简答点「提交答案」同步 AI 批改；进度本地持久化，再进入提示继续/重新开始（02 D16）。
 */
const route = useRoute()
const router = useRouter()

const SESSION_KEY = 'yszx_practice_session'

interface SessionState {
  practiceId: string
  params: PracticeStartParams
  mode: 1 | 2 | 3
  title: string
  questions: PracticeQuestionCard[]
  answers: (string | null)[]
  results: (PracticeResultItem | null)[]
  currentIndex: number
  elapsed: number
  /** 结束/返回的目标页（错题重做 → /wrong-book，缺省题库中心） */
  entry?: string
  /** 考试模式（mode=3）：总时长秒数与交卷标记 */
  examDuration?: number
  examDone?: boolean
}

const session = ref<SessionState | null>(null)
/** 已存档的未完成练习（进入页面时提示继续） */
const savedSession = ref<SessionState | null>(null)
const showContinue = ref(false)
/** 预取（仅用于模式弹窗「共 N 道题」展示，P-P01 无服务端状态可随时重发） */
const prefetch = ref<PracticeStartResult | null>(null)

const grading = ref(false)
const submittingShort = ref(false)
const analysisVisible = ref(false)
const showShortcuts = ref(false)

const practiceId = ref(createPracticeId())
let timerHandle: number | null = null
let enteredAt = Date.now()

/** 错题重做入口（04 §4.5 P-W03：/practice?redo=题目id,题目id…） */
const redoIds = computed<number[]>(() => {
  const raw = route.query.redo
  if (typeof raw !== 'string' || !raw.trim()) return []
  return raw
    .split(',')
    .map((s) => Number(s.trim()))
    .filter((n) => Number.isInteger(n) && n > 0)
})

/** 错题重做组卷失败（如无待复习错题）时的空态 */
const redoEmpty = ref(false)

/** 前端生成的会话标识（P-P01 practiceId，服务端原样回传不校验） */
function createPracticeId(): string {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) {
    return crypto.randomUUID()
  }
  return `p-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
}

// ---------- 计算属性 ----------

const questions = computed(() => session.value?.questions ?? [])
const currentIndex = computed(() => session.value?.currentIndex ?? 0)
const current = computed(() => questions.value[currentIndex.value] ?? null)
const answers = computed(() => session.value?.answers ?? [])
const results = computed(() => session.value?.results ?? [])

const progressPercent = computed(() => {
  const total = questions.value.length
  return total > 0 ? ((currentIndex.value + 1) / total) * 100 : 0
})

const timerText = computed(() => {
  const s = session.value
  // 考试模式：交卷前显示倒计时，交卷后显示实际用时；常规模式显示已用时
  const secs = isExam.value && !isExamDone.value ? examRemaining.value : (s?.elapsed ?? 0)
  const hh = String(Math.floor(secs / 3600)).padStart(2, '0')
  const mm = String(Math.floor((secs % 3600) / 60)).padStart(2, '0')
  const ss = String(secs % 60).padStart(2, '0')
  return `${hh}:${mm}:${ss}`
})

const isLastQuestion = computed(() => currentIndex.value === questions.value.length - 1)

const currentResult = computed(() => results.value[currentIndex.value] ?? null)
const currentAnswer = computed(() => answers.value[currentIndex.value] ?? null)

const currentIsShort = computed(() => current.value?.type === 4)
const currentIsJudge = computed(() => current.value?.type === 3)
const currentIsMulti = computed(() => current.value?.type === 2)

/** 简答文本域草稿（未提交前可编辑） */
const shortDraft = ref('')

const prefetchCount = computed(() => prefetch.value?.questions.length ?? null)

const TYPE_LABELS: Record<number, string> = { 1: '单选题', 2: '多选题', 3: '判断题', 4: '简答题' }

/** 考试模式总时长：30 分钟，到时自动交卷 */
const EXAM_DURATION = 30 * 60

/** 题量自选档位（模式弹窗，10/20/50；候选不足按实际数量出卷，P-P01） */
const COUNT_OPTIONS = [10, 20, 50] as const
const selectedCount = ref(10)
/** 本次实际抽题数展示值（不超过候选池大小） */
const effectiveCount = computed(() =>
  prefetchCount.value !== null
    ? Math.min(selectedCount.value, prefetchCount.value)
    : selectedCount.value,
)

// ---------- 考试模式状态 ----------
const isExam = computed(() => session.value?.mode === 3)
const isExamDone = computed(() => !!session.value?.examDone)
const examSummaryVisible = ref(false)
let examSubmitting = false

const examRemaining = computed(() => {
  const s = session.value
  if (!s?.examDuration) return 0
  return Math.max(0, s.examDuration - s.elapsed)
})

const examStats = computed(() => {
  const total = questions.value.length
  const correct = results.value.filter((r) => r?.isCorrect).length
  const answered = answers.value.filter((a) => a !== null && a !== '').length
  const used = session.value?.elapsed ?? 0
  return {
    total,
    correct,
    answered,
    used,
    score: total > 0 ? Math.round((correct / total) * 100) : 0,
  }
})

// ---------- 作用域参数（题库中心经 query 下发，缺省为综合练习） ----------

function scopeParams(): PracticeStartParams {
  const q = route.query
  const num = (v: unknown): number | undefined => {
    const n = Number(v)
    return Number.isFinite(n) && n > 0 ? n : undefined
  }
  const questionId = num(q.questionId)
  if (questionId) {
    return { source: 'question', questionId }
  }
  const params: PracticeStartParams = { source: 'subject' }
  const subjectId = num(q.subjectId)
  const stageId = num(q.stageId)
  const type = num(q.type)
  const difficulty = num(q.difficulty)
  const count = num(q.count)
  if (subjectId) params.subjectId = subjectId
  if (stageId) params.stageId = stageId
  if (type) params.type = type
  if (difficulty) params.difficulty = difficulty
  if (count) params.count = count
  return params
}

// ---------- 会话持久化 ----------

function saveSession(): void {
  const s = session.value
  if (!s) return
  // 至少产生作答才存档（与原型一致：空开即走不留残档）
  const touched = s.answers.some((a) => a !== null) || s.results.some((r) => r !== null)
  if (!touched) return
  try {
    localStorage.setItem(SESSION_KEY, JSON.stringify(s))
  } catch {
    /* 存储满等异常忽略，不影响答题 */
  }
}

function loadSession(): SessionState | null {
  try {
    const raw = localStorage.getItem(SESSION_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as SessionState
    if (!parsed?.questions?.length || !Array.isArray(parsed.answers)) return null
    return parsed
  } catch {
    return null
  }
}

function clearSession(): void {
  localStorage.removeItem(SESSION_KEY)
  savedSession.value = null
  showContinue.value = false
}

// ---------- 进入页面：恢复提示 / 预取题量 ----------

async function prefetchForCount(): Promise<void> {
  try {
    prefetch.value = await startPractice({
      ...scopeParams(),
      mode: 1,
      practiceId: practiceId.value,
    })
  } catch {
    // 错误提示已由请求拦截器给出（如候选池为空 20009）；模式弹窗不展示题量
    prefetch.value = null
  }
}

onMounted(() => {
  // 错题重做入口优先（P-W03）：已有错题会话则提示续练，否则直接组卷（不出模式选择）
  if (redoIds.value.length > 0) {
    const saved = loadSession()
    if (saved && saved.entry === '/wrong-book') {
      savedSession.value = saved
      showContinue.value = true
    } else {
      void startRedo()
    }
  } else {
    const saved = loadSession()
    if (saved) {
      savedSession.value = saved
      showContinue.value = true
    } else if (route.query.mode === 'random') {
      // 首页「随机练习10题」直达：随机模式抽 10 道（候选不足按实际数量，P-P01）
      void startWithMode(2, 10)
    } else {
      void prefetchForCount()
    }
  }
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('beforeunload', persistOnLeave)
})

onBeforeUnmount(() => {
  stopTimer()
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('beforeunload', persistOnLeave)
})

function persistOnLeave(): void {
  saveSession()
}

// ---------- 模式选择与开始 ----------

async function startWithMode(mode: 1 | 2 | 3, countOverride?: number): Promise<void> {
  try {
    const params: PracticeStartParams = { ...scopeParams(), mode, practiceId: practiceId.value }
    // 题量：显式 countOverride（首页直达）> 作用域 query count > 弹窗自选档位
    if (!params.count) params.count = selectedCount.value
    if (countOverride && countOverride > 0) params.count = countOverride
    const result = await startPractice(params)
    session.value = {
      practiceId: result.practiceId || practiceId.value,
      params,
      mode,
      title: mode === 3 ? `考试 · ${result.title}` : result.title,
      questions: result.questions,
      answers: result.questions.map(() => null),
      results: result.questions.map(() => null),
      currentIndex: 0,
      elapsed: 0,
      ...(mode === 3 ? { examDuration: EXAM_DURATION, examDone: false } : {}),
    }
    analysisVisible.value = false
    shortDraft.value = ''
    enteredAt = Date.now()
    showContinue.value = false
    startTimer()
    saveSession()
  } catch {
    // 错误提示已由请求拦截器统一给出
  }
}

function cancelPractice(): void {
  saveSession()
  void router.push(session.value?.entry ?? '/questions')
}

function continueSaved(): void {
  if (!savedSession.value) return
  session.value = savedSession.value
  showContinue.value = false
  prefetch.value = null
  analysisVisible.value = !!results.value[currentIndex.value] && current.value?.type !== 4
  shortDraft.value = answers.value[currentIndex.value] ?? ''
  enteredAt = Date.now()
  startTimer()
  // 考试恢复：已交卷 → 直接出成绩；到时未交卷 → 自动交卷
  if (isExam.value) {
    if (isExamDone.value) {
      examSummaryVisible.value = true
    } else if (examRemaining.value <= 0) {
      void examSubmit(true)
    }
  }
}

function restartSaved(): void {
  clearSession()
  session.value = null
  if (redoIds.value.length > 0) {
    // 错题重做入口：重新开始 = 重新组卷，不进入模式选择
    redoEmpty.value = false
    void startRedo()
    return
  }
  void prefetchForCount()
  ElMessage.info('已重新开始，请选择练习模式')
}

/** 错题重做组卷（P-W03）：按待复习错题顺序直接进入答题，mode=1 顺序 */
async function startRedo(): Promise<void> {
  try {
    const result = await redoStart(redoIds.value)
    session.value = {
      practiceId: practiceId.value,
      params: { source: 'wrong_redo' },
      mode: 1,
      title: result.title || '错题重做',
      questions: result.questions,
      answers: result.questions.map(() => null),
      results: result.questions.map(() => null),
      currentIndex: 0,
      elapsed: 0,
      entry: '/wrong-book',
    }
    analysisVisible.value = false
    shortDraft.value = ''
    enteredAt = Date.now()
    startTimer()
    saveSession()
  } catch (e) {
    if (String((e as Error)?.message ?? '').includes('待复习')) {
      // 无待复习错题（20009）：页内空态 + 返回浏览（需求 §3.6）
      redoEmpty.value = true
    } else {
      void router.replace('/wrong-book')
    }
  }
}

// ---------- 计时 ----------

function startTimer(): void {
  stopTimer()
  timerHandle = window.setInterval(() => {
    if (!session.value) return
    session.value.elapsed += 1
    if (session.value.elapsed % 5 === 0) saveSession()
    // 考试到时：自动交卷
    if (isExam.value && !isExamDone.value && examRemaining.value <= 0) {
      void examSubmit(true)
    }
  }, 1000)
}

function stopTimer(): void {
  if (timerHandle !== null) {
    window.clearInterval(timerHandle)
    timerHandle = null
  }
}

// ---------- 作答与判分 ----------

/** 当前题已作答未批改的题号（离题/结束前统一提交） */
function pendingIndices(): number[] {
  const pending: number[] = []
  questions.value.forEach((_, i) => {
    if (answers.value[i] !== null && answers.value[i] !== '' && !results.value[i]) {
      pending.push(i)
    }
  })
  return pending
}

async function submitIndices(indices: number[]): Promise<void> {
  const s = session.value
  if (!s || indices.length === 0) return
  const payload: PracticeAnswerInput[] = indices.map((i) => {
    const item: PracticeAnswerInput = {
      questionId: s.questions[i].id,
      answer: s.answers[i] as string,
    }
    if (i === s.currentIndex) {
      item.durationSeconds = Math.max(1, Math.round((Date.now() - enteredAt) / 1000))
    }
    return item
  })
  const result = await submitPractice(s.practiceId, payload, s.mode)
  for (const r of result.results) {
    const idx = s.questions.findIndex((q) => q.id === r.questionId)
    if (idx >= 0) s.results[idx] = r
  }
  saveSession()
}

/** 离开当前题前：已答未批改先提交判分（服务端重判，防前端伪造）；考试模式交卷前不判分 */
async function gradeCurrentIfPending(): Promise<boolean> {
  if (isExam.value) return true
  const i = currentIndex.value
  if (answers.value[i] === null || results.value[i]) return true
  grading.value = true
  try {
    await submitIndices([i])
    return true
  } catch {
    return false
  } finally {
    grading.value = false
  }
}

function selectOption(key: string): void {
  const i = currentIndex.value
  if (results.value[i] || grading.value || submittingShort.value) return
  const s = session.value
  if (!s) return
  if (currentIsMulti.value) {
    const selected = new Set((s.answers[i] ?? '').split(',').filter(Boolean))
    if (selected.has(key)) selected.delete(key)
    else selected.add(key)
    // 按选项顺序拼接，保持 A,B,C 观感
    const ordered = (current.value?.options ?? [])
      .map((o) => o.key)
      .filter((k) => selected.has(k))
    s.answers[i] = ordered.join(',')
  } else {
    s.answers[i] = key
  }
  if (currentIsShort.value) shortDraft.value = s.answers[i] ?? ''
  saveSession()
}

/** 简答提交（P-P02 同步 AI 批改，前端以评分中动画承接）；考试模式仅记录、交卷后统一批改 */
async function submitShort(): Promise<void> {
  const i = currentIndex.value
  const s = session.value
  if (!s || submittingShort.value || results.value[i]) return
  const text = shortDraft.value.trim()
  if (!text) {
    ElMessage.warning('请输入你的回答')
    return
  }
  s.answers[i] = text
  if (isExam.value) {
    saveSession()
    ElMessage.success('已记录本题作答，交卷后统一批改')
    return
  }
  submittingShort.value = true
  try {
    await submitIndices([i])
  } catch {
    // 保留作答内容供重试；错误提示已由拦截器给出
  } finally {
    submittingShort.value = false
  }
}

// ---------- 导航 ----------

async function goTo(index: number): Promise<void> {
  const s = session.value
  if (!s || grading.value || submittingShort.value) return
  if (index < 0 || index >= s.questions.length || index === s.currentIndex) return
  // 已答未批改：先判分再离开（判分失败停留本题）
  const ok = await gradeCurrentIfPending()
  if (!ok) {
    ElMessage.error('判分提交失败，请检查网络后重试')
    return
  }
  switchTo(index)
}

function switchTo(index: number): void {
  const s = session.value
  if (!s) return
  s.currentIndex = index
  enteredAt = Date.now()
  const res = s.results[index]
  analysisVisible.value = !!res && s.questions[index].type !== 4
  shortDraft.value = s.answers[index] ?? ''
  saveSession()
}

async function prevQuestion(): Promise<void> {
  await goTo(currentIndex.value - 1)
}

async function nextQuestion(): Promise<void> {
  const i = currentIndex.value
  if (currentIsShort.value && answers.value[i] === null) {
    ElMessage.warning('请先提交答案')
    return
  }
  if (isLastQuestion.value) {
    await finishFlow()
    return
  }
  await goTo(i + 1)
}

/** 客观题「提交答案」：判分并展示解析（2026-12-03 用户确认：替代「查看解析」按钮）；考试模式不逐题判分 */
const showSubmit = computed(
  () =>
    !!session.value &&
    !!current.value &&
    !currentIsShort.value &&
    !currentResult.value &&
    !isExam.value,
)

async function submitCurrent(): Promise<void> {
  const i = currentIndex.value
  if (!answers.value[i]) {
    ElMessage.warning('请先选择答案')
    return
  }
  grading.value = true
  try {
    await submitIndices([i])
    analysisVisible.value = true
  } catch {
    ElMessage.error('判分提交失败，请检查网络后重试')
  } finally {
    grading.value = false
  }
}

// ---------- 结束练习 / 考试交卷 ----------

async function finishFlow(): Promise<void> {
  if (grading.value || submittingShort.value) return
  if (isExam.value) {
    await examSubmit(false)
    return
  }
  // 存在未提交的简答题：提示并自动跳到该题（不弹确认）
  const unsubmittedShort = questions.value.findIndex(
    (q, i) => q.type === 4 && answers.value[i] === null,
  )
  if (unsubmittedShort >= 0) {
    ElMessage.warning('还有简答题未作答，请完成所有题目')
    await goTo(unsubmittedShort)
    return
  }
  const unanswered = answers.value.filter((a) => a === null).length
  try {
    await ElMessageBox.confirm(
      unanswered > 0 ? `还有${unanswered}道题未完成，确定要结束练习吗？` : '确定要结束练习吗？',
      '结束练习',
      { type: 'warning', confirmButtonText: '结束练习', cancelButtonText: '继续答题' },
    )
  } catch {
    return
  }
  // 确认后：剩余已答未批改题目统一判分落库
  const pending = pendingIndices()
  if (pending.length > 0) {
    grading.value = true
    try {
      await submitIndices(pending)
    } catch {
      ElMessage.error('判分提交失败，练习未结束，请重试')
      return
    } finally {
      grading.value = false
    }
  }
  const entry = session.value?.entry ?? '/questions'
  stopTimer()
  clearSession()
  session.value = null
  ElMessage.success('练习已结束！')
  void router.push(entry)
}

/** 考试交卷：允许未作答；已答未判分题目一次性提交判分，出成绩（auto=到时自动交卷） */
async function examSubmit(auto: boolean): Promise<void> {
  const s = session.value
  if (!s || examSubmitting || s.examDone || grading.value) return
  if (!auto) {
    const unanswered = answers.value.filter((a) => a === null || a === '').length
    try {
      await ElMessageBox.confirm(
        unanswered > 0 ? `还有 ${unanswered} 道题未作答，确定交卷吗？` : '确定交卷吗？',
        '考试交卷',
        { type: 'warning', confirmButtonText: '交卷', cancelButtonText: '继续答题' },
      )
    } catch {
      return
    }
  } else {
    ElMessage.warning('考试时间到，已自动交卷')
  }
  examSubmitting = true
  grading.value = true
  try {
    const pending = pendingIndices()
    if (pending.length > 0) await submitIndices(pending)
    s.examDone = true
    examSummaryVisible.value = true
    stopTimer()
    saveSession()
    if (!auto) ElMessage.success('已交卷，成绩已生成')
  } catch {
    ElMessage.error('交卷失败，请检查网络后重试')
  } finally {
    grading.value = false
    examSubmitting = false
  }
}

/** 考试成绩页 → 返回题库 */
function examExit(): void {
  const entry = session.value?.entry ?? '/questions'
  stopTimer()
  clearSession()
  session.value = null
  examSummaryVisible.value = false
  void router.push(entry)
}

// ---------- 展示辅助 ----------

function optionSelectedKeys(): string[] {
  const ans = currentAnswer.value
  if (!ans) return []
  if (currentIsMulti.value) return ans.split(',').filter(Boolean)
  return [ans]
}

/** 选项状态：批改后正确=correct、错选=wrong；未批改选中=selected */
function optionClass(key: string): Record<string, boolean> {
  const res = currentResult.value
  const selected = optionSelectedKeys()
  if (res) {
    const correctSet = currentIsJudge.value
      ? [res.answer]
      : res.answer.split(',').filter(Boolean)
    if (correctSet.includes(key)) return { correct: true }
    if (selected.includes(key)) return { wrong: true }
    return {}
  }
  return { selected: selected.includes(key) }
}

/** 判断题伪选项（options 为空数组，前端按正确/错误渲染） */
const JUDGE_KEYS = ['正确', '错误']

function judgeOptionClass(key: string): Record<string, boolean> {
  const res = currentResult.value
  const selected = currentAnswer.value
  if (res) {
    if (res.answer === key) return { correct: true }
    if (selected === key) return { wrong: true }
    return {}
  }
  return { selected: selected === key }
}

/** 答题卡状态：当前=active、判错=wrong、已答=answered、未答=白 */
function navClass(index: number): Record<string, boolean> {
  if (index === currentIndex.value) return { active: true }
  const res = results.value[index]
  if (res && !res.isCorrect) return { wrong: true }
  if (answers.value[index] !== null) return { answered: true }
  return {}
}

function typeLabel(type: number): string {
  return TYPE_LABELS[type] ?? '题目'
}

// ---------- 键盘快捷键（需求 §3.5） ----------

function onKeydown(e: KeyboardEvent): void {
  const target = e.target as HTMLElement | null
  const inInput = !!target && (target.tagName === 'TEXTAREA' || target.tagName === 'INPUT')

  if (e.key === '?' && !inInput) {
    showShortcuts.value = !showShortcuts.value
    return
  }
  if (e.key === 'Escape') {
    if (showShortcuts.value) {
      showShortcuts.value = false
      return
    }
    if (!session.value) {
      cancelPractice()
    }
    return
  }
  if (!session.value) return
  if (grading.value || submittingShort.value) return

  if (e.key === 'ArrowLeft') {
    e.preventDefault()
    void prevQuestion()
  } else if (e.key === 'ArrowRight') {
    e.preventDefault()
    void nextQuestion()
  } else if (e.key === 'Enter' && !inInput) {
    e.preventDefault()
    if (currentIsShort.value && !currentResult.value) {
      void submitShort()
    } else if (showSubmit.value && answers.value[currentIndex.value]) {
      // Enter = 提交答案 / 下一题（需求 §3.5 快捷键）
      void submitCurrent()
    } else {
      void nextQuestion()
    }
  }
}
</script>

<template>
  <div class="practice-page" :class="{ idle: !session }">
    <!-- ================= 错题重做入口态（P-W03：组卷中 / 无待复习错题） ================= -->
    <div
      v-if="!session && redoIds.length > 0 && !showContinue"
      class="redo-entry"
      :class="{ loading: !redoEmpty }"
    >
      <template v-if="redoEmpty">
        <div class="redo-empty-icon">📭</div>
        <p class="redo-empty-text">没有待复习的错题</p>
        <el-button type="primary" @click="router.push('/wrong-book')">返回浏览</el-button>
      </template>
      <template v-else>
        <div class="ai-spinner" />
        <p class="redo-empty-text">正在组卷，准备错题重做…</p>
      </template>
    </div>

    <!-- ================= 模式选择（进入页面即弹出） ================= -->
    <div v-else-if="!session" class="mode-picker-overlay">
      <div class="mode-picker">
        <div class="mode-picker-header">
          <div>
            <div class="mode-picker-title">选择练习模式</div>
            <div class="mode-picker-subtitle">
              <template v-if="prefetchCount !== null">
                共 <strong>{{ prefetchCount }}</strong> 道题 · 本次抽取 <strong>{{ effectiveCount }}</strong> 道
              </template>
              <template v-else>本次抽取 <strong>{{ effectiveCount }}</strong> 道题</template>
            </div>
          </div>
          <button class="mode-close" type="button" title="取消，返回题库" @click="cancelPractice">✕</button>
        </div>
        <!-- 题量自选：10 / 20 / 50 -->
        <div class="count-select">
          <span class="count-label">题目数量</span>
          <div class="count-options">
            <button
              v-for="c in COUNT_OPTIONS"
              :key="c"
              type="button"
              class="count-chip"
              :class="{ active: selectedCount === c }"
              :disabled="prefetchCount !== null && c > prefetchCount && c !== 10"
              @click="selectedCount = c"
            >
              {{ c }} 道
            </button>
          </div>
        </div>
        <div class="mode-picker-body">
          <button class="mode-card" type="button" @click="startWithMode(1)">
            <span class="mode-card-icon">📝</span>
            <span class="mode-card-name">顺序练习</span>
            <span class="mode-card-desc">按题库顺序逐题作答</span>
          </button>
          <button class="mode-card" type="button" @click="startWithMode(2)">
            <span class="mode-card-icon">🔀</span>
            <span class="mode-card-name">随机练习</span>
            <span class="mode-card-desc">打乱题目顺序作答</span>
          </button>
          <button class="mode-card mode-card-exam" type="button" @click="startWithMode(3)">
            <span class="mode-card-icon">🎯</span>
            <span class="mode-card-name">考试模式</span>
            <span class="mode-card-desc">30分钟限时，交卷后统一判分</span>
          </button>
        </div>
      </div>

      <!-- 继续练习提示（存档优先于重新选模式） -->
      <div v-if="showContinue" class="continue-toast">
        <span>📌 检测到未完成的练习，是否继续？</span>
        <div class="continue-toast-actions">
          <el-button size="small" type="primary" @click="continueSaved">继续</el-button>
          <el-button size="small" @click="restartSaved">重新开始</el-button>
        </div>
      </div>
    </div>

    <!-- ================= 答题视图 ================= -->
    <div v-else class="practice-layout">
      <!-- 左侧面板 -->
      <aside class="side-panel">
        <button class="back-btn" type="button" @click="cancelPractice">← 返回题库</button>
        <div class="practice-title">{{ session.title }}</div>
        <div class="practice-progress">
          <div class="progress-track">
            <div class="progress-fill" :style="{ width: `${progressPercent}%` }" />
          </div>
          <span class="progress-text">{{ currentIndex + 1 }}/{{ questions.length }}</span>
        </div>

        <div class="timer-box" :class="{ exam: isExam, done: isExamDone }">
          <span>⏱️</span>
          <span class="timer-label">{{ isExam ? (isExamDone ? '已用' : '剩余') : '已用' }}</span>
          <span class="timer-time">{{ timerText }}</span>
        </div>

        <div class="nav-label">答题卡</div>
        <div class="question-nav">
          <button
            v-for="(q, i) in questions"
            :key="q.id"
            class="nav-item"
            :class="navClass(i)"
            type="button"
            @click="goTo(i)"
          >
            {{ i + 1 }}
          </button>
        </div>

        <div class="side-footer">
          <template v-if="isExam && isExamDone">
            <el-button class="finish-btn" type="primary" @click="examExit">返回题库</el-button>
          </template>
          <el-button
            v-else
            class="finish-btn"
            type="primary"
            :disabled="grading || submittingShort"
            @click="finishFlow"
          >
            {{ isExam ? '交 卷' : '结束练习' }}
          </el-button>
        </div>
      </aside>

      <!-- 右侧答题区 -->
      <main class="answer-area">
        <!-- 判分弹窗（装饰化：居中卡片 + 转环 + 说明） -->
        <div v-if="grading" class="grading-mask">
          <div class="grading-card">
            <div class="grading-spinner ai-spinner"></div>
            <div class="grading-title">
              {{ isExam && !isExamDone ? '正在交卷，统一判分中…' : '正在判分…' }}
            </div>
            <div class="grading-sub">客观题即时校验 · 简答由 AI 批改，请稍候</div>
            <div class="grading-bar"><span></span></div>
          </div>
        </div>

        <!-- 题目卡片 -->
        <section class="question-card">
          <span class="question-type" :class="`t${current.type}`">{{ typeLabel(current.type) }}</span>
          <div class="question-content">{{ current.content }}</div>

          <!-- 选择题 / 判断题选项 -->
          <div v-if="!currentIsShort" class="options-list">
            <template v-if="currentIsJudge">
              <div
                v-for="key in JUDGE_KEYS"
                :key="key"
                class="option-item"
                :class="judgeOptionClass(key)"
                @click="selectOption(key)"
              >
                <div class="option-label">{{ key === '正确' ? '✓' : '✗' }}</div>
                <div class="option-content">{{ key }}</div>
              </div>
            </template>
            <template v-else>
              <div
                v-for="opt in current.options"
                :key="opt.key"
                class="option-item"
                :class="optionClass(opt.key)"
                @click="selectOption(opt.key)"
              >
                <div class="option-label">{{ opt.key }}</div>
                <div class="option-content">{{ opt.text }}</div>
              </div>
            </template>
          </div>

          <!-- 简答题 -->
          <div v-else class="short-area">
            <textarea
              v-model="shortDraft"
              class="short-textarea"
              rows="6"
              placeholder="请输入你的回答..."
              :disabled="!!currentResult || submittingShort"
            />
            <el-button
              v-if="!currentResult"
              type="primary"
              :loading="submittingShort"
              @click="submitShort"
            >
              {{ isExam ? '确认作答' : '提交答案' }}
            </el-button>
          </div>

          <!-- AI 评分中 -->
          <div v-if="submittingShort" class="ai-loading">
            <div class="ai-spinner" />
            <span>AI 评分中<span class="ai-dots">...</span></span>
          </div>

          <!-- AI 评分结果（简答） -->
          <div v-if="currentIsShort && currentResult?.aiFeedback" class="ai-grading">
            <div v-if="currentResult.degraded" class="ai-degraded">
              ⚠️ AI 服务暂不可用，已按关键词规则判分，仅供参考，建议人工复核
            </div>
            <div class="ai-grading-header">
              <span class="ai-icon">🤖</span>
              <span class="ai-title">AI 评分结果</span>
              <span
                class="ai-score"
                :class="{
                  high: currentResult.aiFeedback.score >= 8,
                  medium: currentResult.aiFeedback.score >= 6 && currentResult.aiFeedback.score < 8,
                  low: currentResult.aiFeedback.score < 6,
                }"
              >
                {{ currentResult.aiFeedback.score }}/10分
              </span>
              <span class="ai-verdict" :class="currentResult.isCorrect ? 'pass' : 'fail'">
                {{ currentResult.isCorrect ? '✓ 通过' : '✕ 未通过' }}
              </span>
            </div>
            <div class="ai-section">
              <div class="ai-section-title">💬 评语</div>
              <div class="ai-section-content">{{ currentResult.aiFeedback.feedback }}</div>
            </div>
            <div class="ai-section">
              <div class="ai-section-title">🎯 关键点</div>
              <div class="ai-key-points">
                <span v-for="(kp, idx) in currentResult.aiFeedback.keyPoints" :key="idx" class="ai-kp">
                  {{ kp }}
                </span>
              </div>
            </div>
            <div class="ai-section">
              <div class="ai-section-title">📖 参考答案</div>
              <div class="ai-section-content reference">{{ currentResult.aiFeedback.reference }}</div>
            </div>
          </div>
        </section>

        <!-- 答案解析（客观题） -->
        <section
          v-if="!currentIsShort && currentResult && analysisVisible"
          class="analysis-card"
        >
          <div class="analysis-header">
            <span class="analysis-icon">📝</span>
            <span class="analysis-title">答案解析</span>
            <span class="analysis-badge" :class="currentResult.isCorrect ? 'correct' : 'wrong'">
              {{ currentResult.isCorrect ? '✓ 回答正确' : '✕ 回答错误' }}
            </span>
          </div>
          <div class="analysis-body">
            <p><strong>正确答案：{{ currentResult.answer }}</strong></p>
            <p class="analysis-text">{{ currentResult.analysis || '暂无解析' }}</p>
          </div>
        </section>

        <!-- 底部操作：客观题先「提交答案」判分（原「查看解析」按钮已删除） -->
        <footer class="practice-footer">
          <el-button :disabled="currentIndex === 0 || grading" @click="prevQuestion">
            上一题
          </el-button>
          <div class="footer-right">
            <el-button
              v-if="showSubmit"
              type="primary"
              :disabled="grading"
              @click="submitCurrent"
            >
              提交答案
            </el-button>
            <el-button
              :type="showSubmit ? undefined : 'primary'"
              :disabled="grading"
              @click="nextQuestion"
            >
              {{ isLastQuestion ? '完成' : '下一题' }}
            </el-button>
          </div>
        </footer>
      </main>

      <!-- 考试成绩（交卷后展示；关闭后可逐题查看解析，错题按规则入错题本） -->
      <div v-if="isExam && isExamDone && examSummaryVisible" class="exam-summary-overlay">
        <div class="exam-summary">
          <div class="exam-summary-kicker">EXAM REPORT</div>
          <div class="exam-summary-title">考试成绩</div>
          <div class="exam-score">
            {{ examStats.score }}<span class="exam-score-unit">分</span>
          </div>
          <div class="exam-summary-grid">
            <div class="exam-stat">
              <b>{{ examStats.correct }}</b>
              <span>答对题数</span>
            </div>
            <div class="exam-stat">
              <b>{{ examStats.total }}</b>
              <span>总题数</span>
            </div>
            <div class="exam-stat">
              <b>{{ examStats.answered }}</b>
              <span>已作答</span>
            </div>
            <div class="exam-stat">
              <b>{{ timerText }}</b>
              <span>用时</span>
            </div>
          </div>
          <div class="exam-summary-actions">
            <el-button @click="examSummaryVisible = false">查看解析</el-button>
            <el-button type="primary" @click="examExit">返回题库</el-button>
          </div>
          <p class="exam-summary-tip">关闭本页可逐题回顾答题卡与解析，错题将自动进入错题本</p>
        </div>
      </div>
    </div>

    <!-- 键盘快捷键 -->
    <div class="shortcuts-fab">
      <div v-if="showShortcuts" class="shortcuts-panel">
        <div class="shortcuts-title">⌨️ 键盘快捷键</div>
        <div class="shortcut-row"><span class="key">←</span><span>上一题</span></div>
        <div class="shortcut-row"><span class="key">→</span><span>下一题</span></div>
        <div class="shortcut-row"><span class="key">Enter</span><span>提交答案 / 下一题</span></div>
        <div class="shortcut-row"><span class="key">?</span><span>显示快捷键</span></div>
      </div>
      <button class="shortcuts-btn" type="button" title="键盘快捷键" @click="showShortcuts = !showShortcuts">
        ⌨️
      </button>
    </div>
  </div>
</template>

<style scoped>
.practice-page {
  min-height: calc(100vh - 60px);
  background: var(--bg-section);
  position: relative;
}

/* ================= 错题重做入口态 ================= */
.redo-entry {
  min-height: calc(100vh - 60px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 16px;
  background: var(--bg-section);
}
.redo-entry.loading {
  cursor: progress;
}
.redo-empty-icon {
  font-size: 48px;
}
.redo-entry .ai-spinner {
  width: 36px;
  height: 36px;
  border-width: 4px;
}
.redo-empty-text {
  margin: 0;
  font-size: 15px;
  color: var(--text-secondary);
}

/* ================= 模式选择 ================= */
.mode-picker-overlay {
  min-height: calc(100vh - 60px);
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg-section);
  position: relative;
}
.mode-picker {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  box-shadow: 0 16px 48px rgb(0 0 0 / 10%);
  width: 520px;
  max-width: calc(100vw - 32px);
  padding: 28px 32px;
  animation: fadeInUp 0.3s ease;
}
.mode-picker-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 24px;
}
.mode-picker-title {
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
}
.mode-picker-subtitle {
  margin-top: 6px;
  font-size: 13px;
  color: var(--text-secondary);
}
.mode-picker-subtitle strong {
  color: var(--color-primary);
  font-size: 15px;
}
.mode-close {
  border: none;
  background: var(--bg-hover);
  width: 32px;
  height: 32px;
  border-radius: 2px;
  cursor: pointer;
  color: var(--text-secondary);
  font-size: 14px;
}
.mode-close:hover {
  color: var(--danger);
}
/* 题量自选（10/20/50） */
.count-select {
  display: flex;
  align-items: center;
  gap: 16px;
  margin: -8px 0 18px;
}
.count-label {
  font-size: 13px;
  color: var(--text-secondary);
  letter-spacing: 0.12em;
}
.count-options {
  display: flex;
  gap: 8px;
}
.count-chip {
  padding: 7px 22px;
  border: 1px solid var(--border-color);
  border-radius: 2px;
  background: var(--bg-primary);
  color: var(--text-primary);
  font-size: 14px;
  cursor: pointer;
  transition: all 0.15s ease;
}
.count-chip:hover:not(:disabled) {
  border-color: var(--color-primary);
  color: var(--color-primary);
}
.count-chip.active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #fff;
  font-weight: 600;
}
.count-chip:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.mode-picker-body {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
}
.mode-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 28px 16px;
  border: 2px solid var(--border-color);
  border-radius: 2px;
  background: var(--bg-primary);
  cursor: pointer;
  transition: all 0.2s;
}
.mode-card:hover {
  border-color: var(--color-primary);
  transform: translateY(-2px);
  box-shadow: 0 8px 20px rgb(102 126 234 / 15%);
}
.mode-card-icon {
  font-size: 34px;
}
.mode-card-name {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}
.mode-card-desc {
  font-size: 12px;
  color: var(--text-secondary);
}
/* 考试模式卡：朱砂描边突出 */
.mode-card-exam {
  border-color: rgb(191 59 34 / 45%);
}
.mode-card-exam:hover {
  border-color: var(--color-primary);
}
.mode-card-exam .mode-card-name {
  color: var(--color-primary);
}

/* 计时器标签（考试=倒计时） */
.timer-label {
  font-size: 11px;
  color: var(--text-secondary);
  letter-spacing: 0.08em;
}
.timer-box.exam .timer-time {
  color: var(--color-primary);
  font-weight: 700;
}
.timer-box.exam:not(.done) .timer-time {
  animation: exam-pulse 1s ease-in-out infinite;
}
@keyframes exam-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.55;
  }
}

/* ================= 考试成绩 ================= */
.exam-summary-overlay {
  position: absolute;
  inset: 0;
  z-index: 30;
  background: rgb(23 21 15 / 45%);
  display: flex;
  align-items: center;
  justify-content: center;
  backdrop-filter: blur(3px);
}
.exam-summary {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-top: 4px solid var(--color-primary);
  border-radius: 4px;
  padding: 36px 44px;
  width: min(460px, 92%);
  text-align: center;
  box-shadow: 0 24px 64px rgb(0 0 0 / 0.25);
  animation: exam-rise 0.35s ease;
}
@keyframes exam-rise {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}
.exam-summary-kicker {
  font-size: 11px;
  letter-spacing: 0.3em;
  color: var(--color-primary);
  font-weight: 600;
}
.exam-summary-title {
  font-family: var(--font-display, Georgia, serif);
  font-size: 22px;
  font-weight: 700;
  margin: 8px 0 4px;
}
.exam-score {
  font-family: var(--font-display, Georgia, serif);
  font-size: 64px;
  font-weight: 700;
  color: var(--color-primary);
  line-height: 1.2;
  margin: 8px 0 18px;
}
.exam-score-unit {
  font-size: 20px;
  margin-left: 4px;
}
.exam-summary-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  padding: 16px 0;
  border-top: 1px solid var(--border-color);
  border-bottom: 1px solid var(--border-color);
  margin-bottom: 20px;
}
.exam-stat b {
  display: block;
  font-size: 18px;
  font-family: var(--font-display, Georgia, serif);
}
.exam-stat span {
  font-size: 12px;
  color: var(--text-secondary);
}
.exam-summary-actions {
  display: flex;
  gap: 12px;
  justify-content: center;
}
.exam-summary-tip {
  margin: 16px 0 0;
  font-size: 12px;
  color: var(--text-secondary);
}

.continue-toast {
  position: absolute;
  bottom: 36px;
  left: 50%;
  transform: translateX(-50%);
  display: flex;
  align-items: center;
  gap: 14px;
  background: var(--text-primary);
  color: #fff;
  padding: 12px 18px;
  border-radius: 2px;
  box-shadow: 0 8px 24px rgb(0 0 0 / 20%);
  font-size: 14px;
  animation: fadeInUp 0.3s ease;
}
.continue-toast-actions {
  display: flex;
  gap: 8px;
}

/* ================= 答题布局 ================= */
.practice-layout {
  position: relative;
  display: flex;
  min-height: calc(100vh - 60px);
}

.side-panel {
  width: 264px;
  flex-shrink: 0;
  background: var(--bg-primary);
  border-right: 1px solid var(--border-color);
  padding: 20px 18px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  position: sticky;
  top: 60px;
  height: calc(100vh - 60px);
  overflow-y: auto;
}
.back-btn {
  align-self: flex-start;
  border: none;
  background: none;
  color: var(--text-secondary);
  font-size: 13px;
  cursor: pointer;
  padding: 4px 0;
}
.back-btn:hover {
  color: var(--color-primary);
}
.practice-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary);
  line-height: 1.4;
}
.practice-progress {
  display: flex;
  align-items: center;
  gap: 10px;
}
.progress-track {
  flex: 1;
  height: 8px;
  background: #eef1f5;
  border-radius: 2px;
  overflow: hidden;
}
.progress-fill {
  height: 100%;
  background: linear-gradient(135deg, var(--color-primary), var(--color-primary-light));
  border-radius: inherit;
  transition: width 0.3s ease;
}
.progress-text {
  font-size: 13px;
  color: var(--text-secondary);
  white-space: nowrap;
}
.timer-box {
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--bg-section);
  border-radius: 2px;
  padding: 10px 12px;
  font-size: 14px;
  color: var(--text-secondary);
}
.timer-time {
  font-family: 'Consolas', monospace;
  font-weight: 600;
  color: var(--text-primary);
  letter-spacing: 1px;
}
.nav-label {
  font-size: 14px;
  color: var(--text-secondary);
}
.question-nav {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 8px;
}
.nav-item {
  aspect-ratio: 1;
  border: 1px solid var(--border-color);
  border-radius: 2px;
  background: var(--bg-primary);
  color: var(--text-secondary);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s;
}
.nav-item:hover {
  border-color: var(--color-primary);
}
.nav-item.answered {
  background: #67c23a;
  border-color: #67c23a;
  color: #fff;
}
.nav-item.wrong {
  background: #f56c6c;
  border-color: #f56c6c;
  color: #fff;
}
.nav-item.active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #fff;
  font-weight: 700;
}
.side-footer {
  margin-top: auto;
}
.finish-btn {
  width: 100%;
}

/* ================= 答题区 ================= */
.answer-area {
  flex: 1;
  padding: 24px 28px 40px;
  min-width: 0;
  position: relative;
}
/* 判分弹窗：全遮罩 + 居中装饰卡片 */
.grading-mask {
  position: absolute;
  inset: 0;
  background: rgb(23 21 15 / 45%);
  z-index: 40;
  display: flex;
  align-items: center;
  justify-content: center;
  backdrop-filter: blur(3px);
}
.grading-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-top: 4px solid var(--color-primary);
  border-radius: 4px;
  padding: 36px 48px;
  min-width: 300px;
  text-align: center;
  box-shadow: 0 24px 64px rgb(0 0 0 / 0.28);
  animation: exam-rise 0.3s ease;
}
.grading-spinner {
  width: 46px !important;
  height: 46px !important;
  border-width: 5px !important;
  border-color: rgb(191 59 34 / 20%) !important;
  border-top-color: var(--color-primary) !important;
  margin: 0 auto;
}
.grading-title {
  font-size: 17px;
  font-weight: 700;
  color: var(--text-primary);
  margin-top: 18px;
  letter-spacing: 0.04em;
}
.grading-sub {
  font-size: 12.5px;
  color: var(--text-secondary);
  margin-top: 8px;
  letter-spacing: 0.04em;
}
.grading-bar {
  height: 4px;
  background: var(--bg-section);
  border-radius: 2px;
  overflow: hidden;
  margin-top: 18px;
}
.grading-bar span {
  display: block;
  height: 100%;
  width: 40%;
  background: linear-gradient(90deg, transparent, var(--color-primary), transparent);
  border-radius: 2px;
  animation: grading-slide 1.2s ease-in-out infinite;
}
@keyframes grading-slide {
  0% {
    transform: translateX(-100%);
  }
  100% {
    transform: translateX(350%);
  }
}

.question-card,
.analysis-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  box-shadow: 0 2px 10px rgb(0 0 0 / 4%);
  padding: 26px 30px;
  max-width: 900px;
  margin: 0 auto;
}
.question-type {
  display: inline-block;
  padding: 3px 12px;
  border-radius: 2px;
  font-size: 12px;
  font-weight: 600;
  background: rgb(102 126 234 / 10%);
  color: var(--color-primary);
  margin-bottom: 14px;
}
.question-type.t2 {
  background: rgb(230 162 60 / 12%);
  color: #e6a23c;
}
.question-type.t3 {
  background: rgb(103 194 58 / 12%);
  color: #67c23a;
}
.question-type.t4 {
  background: rgb(245 108 108 / 10%);
  color: #f56c6c;
}
.question-content {
  font-size: 16px;
  line-height: 1.7;
  color: var(--text-primary);
  font-weight: 500;
  white-space: pre-wrap;
  margin-bottom: 20px;
}

.options-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.option-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 14px 16px;
  border: 1.5px solid var(--border-color);
  border-radius: 2px;
  cursor: pointer;
  transition: all 0.15s;
  background: var(--bg-primary);
}
.option-item:hover {
  border-color: var(--color-primary);
  background: rgb(102 126 234 / 4%);
}
.option-label {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--bg-hover);
  color: var(--text-secondary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 700;
  flex-shrink: 0;
}
.option-content {
  flex: 1;
  font-size: 14px;
  line-height: 1.6;
  color: var(--text-primary);
  padding-top: 3px;
}
.option-item.selected {
  border-color: var(--color-primary);
  background: rgb(102 126 234 / 6%);
}
.option-item.selected .option-label {
  background: var(--color-primary);
  color: #fff;
}
.option-item.correct {
  border-color: #67c23a;
  background: rgb(103 194 58 / 8%);
  cursor: default;
}
.option-item.correct .option-label {
  background: #67c23a;
  color: #fff;
}
.option-item.wrong {
  border-color: #f56c6c;
  background: rgb(245 108 108 / 7%);
  cursor: default;
}
.option-item.wrong .option-label {
  background: #f56c6c;
  color: #fff;
}

/* 简答 */
.short-area {
  display: flex;
  flex-direction: column;
  gap: 14px;
  align-items: flex-end;
}
.short-textarea {
  width: 100%;
  border: 1.5px solid var(--border-color);
  border-radius: 2px;
  padding: 14px;
  font-size: 14px;
  line-height: 1.7;
  font-family: inherit;
  resize: vertical;
  background: var(--bg-primary);
  color: var(--text-primary);
  box-sizing: border-box;
}
.short-textarea:focus {
  outline: none;
  border-color: var(--color-primary);
}
.short-textarea:disabled {
  background: var(--bg-section);
  color: var(--text-secondary);
}

/* AI 评分中 */
.ai-loading {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 18px;
  padding: 14px 18px;
  background: rgb(102 126 234 / 6%);
  border-radius: 2px;
  color: var(--color-primary);
  font-size: 14px;
  font-weight: 600;
}
.ai-spinner {
  width: 20px;
  height: 20px;
  border: 3px solid rgb(102 126 234 / 25%);
  border-top-color: var(--color-primary);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}
.ai-dots {
  animation: blink 1.2s infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
@keyframes blink {
  0%,
  100% {
    opacity: 0.3;
  }
  50% {
    opacity: 1;
  }
}

/* AI 评分结果 */
.ai-grading {
  margin-top: 18px;
  border: 1px solid rgb(102 126 234 / 25%);
  border-radius: 2px;
  overflow: hidden;
  animation: fadeInUp 0.3s ease;
}
.ai-degraded {
  background: rgb(230 162 60 / 12%);
  color: #b88230;
  font-size: 13px;
  padding: 10px 16px;
  border-bottom: 1px solid rgb(230 162 60 / 25%);
}
.ai-grading-header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 18px;
  background: linear-gradient(90deg, rgb(102 126 234 / 10%), transparent);
}
.ai-icon {
  font-size: 20px;
}
.ai-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
  flex: 1;
}
.ai-score {
  padding: 3px 12px;
  border-radius: 2px;
  font-size: 13px;
  font-weight: 700;
  color: #fff;
}
.ai-score.high {
  background: #67c23a;
}
.ai-score.medium {
  background: #e6a23c;
}
.ai-score.low {
  background: #f56c6c;
}
.ai-verdict {
  font-size: 13px;
  font-weight: 600;
}
.ai-verdict.pass {
  color: #67c23a;
}
.ai-verdict.fail {
  color: #f56c6c;
}
.ai-section {
  padding: 12px 18px;
  border-top: 1px dashed var(--border-color);
}
.ai-section-title {
  font-size: 13px;
  color: var(--text-secondary);
  margin-bottom: 6px;
}
.ai-section-content {
  font-size: 14px;
  color: var(--text-primary);
  line-height: 1.7;
  white-space: pre-wrap;
}
.ai-section-content.reference {
  background: var(--bg-section);
  border-radius: 2px;
  padding: 10px 12px;
}
.ai-key-points {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.ai-kp {
  font-size: 13px;
  padding: 4px 10px;
  border-radius: 6px;
  background: var(--bg-hover);
  color: var(--text-primary);
}

/* 答案解析 */
.analysis-card {
  margin-top: 20px;
  animation: fadeInUp 0.3s ease;
}
.analysis-header {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}
.analysis-icon {
  font-size: 18px;
}
.analysis-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
  flex: 1;
}
.analysis-badge {
  padding: 4px 12px;
  border-radius: 2px;
  font-size: 13px;
  font-weight: 600;
}
.analysis-badge.correct {
  background: rgb(103 194 58 / 12%);
  color: #67c23a;
}
.analysis-badge.wrong {
  background: rgb(245 108 108 / 10%);
  color: #f56c6c;
}
.analysis-body p {
  margin: 0;
  font-size: 14px;
  color: var(--text-primary);
}
.analysis-text {
  margin-top: 12px !important;
  color: var(--text-secondary) !important;
  line-height: 1.7;
  white-space: pre-wrap;
}

/* 底部操作 */
.practice-footer {
  max-width: 900px;
  margin: 22px auto 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.footer-right {
  display: flex;
  gap: 10px;
}

/* 快捷键 */
.shortcuts-fab {
  position: fixed;
  right: 22px;
  bottom: 26px;
  z-index: 30;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 10px;
}
.shortcuts-btn {
  width: 42px;
  height: 42px;
  border-radius: 50%;
  border: 1px solid var(--border-color);
  background: var(--bg-primary);
  font-size: 18px;
  cursor: pointer;
  box-shadow: 0 4px 12px rgb(0 0 0 / 10%);
}
.shortcuts-panel {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  padding: 14px 18px;
  box-shadow: 0 10px 30px rgb(0 0 0 / 12%);
  width: 220px;
}
.shortcuts-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: 10px;
}
.shortcut-row {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 13px;
  color: var(--text-secondary);
  padding: 5px 0;
}
.shortcut-row .key {
  min-width: 54px;
  text-align: center;
  background: var(--bg-hover);
  border: 1px solid var(--border-color);
  border-radius: 6px;
  padding: 2px 8px;
  font-size: 12px;
  color: var(--text-primary);
}

@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

/* ================= 响应式 ================= */
@media (max-width: 900px) {
  .practice-layout {
    flex-direction: column;
  }
  .side-panel {
    width: 100%;
    height: auto;
    position: static;
    border-right: none;
    border-bottom: 1px solid var(--border-color);
  }
  .question-nav {
    grid-template-columns: repeat(10, 1fr);
  }
  .answer-area {
    padding: 16px;
  }
  .question-card,
  .analysis-card {
    padding: 18px;
  }
  .mode-picker-body {
    grid-template-columns: 1fr;
  }
}
</style>
