<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getInterviewConfig, startInterview, type InterviewConfig } from '@/api/modules/interview'
import { saveInterviewSession, type InterviewLocalSession } from './session'

/**
 * AI 面试配置（需求 §3.8.1；04 §4.7 P-I01/P-I02）：
 * 技术方向 8 项单选（默认 AI应用与智能体开发）+ 难度 3 项单选（默认中等）+
 * 题量下拉（默认 10）+ 超时固定 5 分钟 + 今日剩余配额（每日 5 次）。
 * 「开始AI面试」→ P-I02 发起（扣配额、服务端出题写 Redis 暂存）→ 本地会话落盘 → 进入面试页。
 * 支持面试记录「再来一次」携带 subjectId/difficulty 预选。
 */
const router = useRouter()
const route = useRoute()

const config = ref<InterviewConfig | null>(null)
const loading = ref(false)
const starting = ref(false)

const selectedSubjectId = ref<number>(0)
const selectedDifficulty = ref(2)
const selectedCount = ref(10)

/** 方向图标（展示用，与学科种子图标一致；未知方向回退 🎯） */
const SUBJECT_ICONS: Record<string, string> = {
  AI应用与智能体开发: '🤖',
  AI大模型开发: '🧠',
  AI具身智能机器人开发: '🦾',
  AI嵌入式_机器人开发: '🔩',
  AI测试: '🧪',
  AI运维: '🔧',
  AI视觉设计: '🎨',
  AI视频与短剧创作: '🎬',
}

const DIFFICULTIES = [
  { value: 1, badge: '简单', title: '基础面试', desc: '适合初学者，考察基础知识掌握程度，题目较为基础', cls: 'easy' },
  { value: 2, badge: '中等', title: '进阶面试', desc: '适合有1-3年经验，考察实际应用能力和项目经验', cls: 'medium' },
  { value: 3, badge: '困难', title: '高级面试', desc: '适合资深开发者，考察架构设计和深度技术理解', cls: 'hard' },
]

const quotaExhausted = computed(() => (config.value?.remainingCount ?? 1) <= 0)

function subjectIcon(name: string): string {
  return SUBJECT_ICONS[name] ?? '🎯'
}

async function loadConfig(): Promise<void> {
  loading.value = true
  try {
    config.value = await getInterviewConfig()
    // 默认方向 = 第一个学科（AI应用与智能体开发）；支持「再来一次」query 预选
    const querySubjectId = Number(route.query.subjectId)
    const fromQuery = config.value.subjects.find((s) => s.subjectId === querySubjectId)
    selectedSubjectId.value = fromQuery?.subjectId ?? config.value.subjects[0]?.subjectId ?? 0
    const queryDifficulty = Number(route.query.difficulty)
    selectedDifficulty.value = [1, 2, 3].includes(queryDifficulty)
      ? queryDifficulty
      : 2
    selectedCount.value = config.value.defaultCount
  } catch {
    /* 错误提示已由请求拦截器给出 */
  } finally {
    loading.value = false
  }
}

async function start(): Promise<void> {
  if (!config.value) return
  if (quotaExhausted.value) {
    ElMessage.warning('今日 AI 面试次数已用尽，明天 0 点重置')
    return
  }
  starting.value = true
  try {
    const result = await startInterview({
      subjectId: selectedSubjectId.value,
      difficulty: selectedDifficulty.value,
      count: selectedCount.value,
    })
    const subject = config.value.subjects.find((s) => s.subjectId === selectedSubjectId.value)
    const session: InterviewLocalSession = {
      sessionId: result.sessionId,
      subjectId: selectedSubjectId.value,
      subjectName: subject?.subjectName ?? '',
      difficulty: selectedDifficulty.value,
      count: result.questionCount,
      introContent: result.intro.content,
      messages: [],
      current: null,
      questions: [],
      answers: [],
      introAnswer: null,
      followupRounds: {},
      followupCount: 0,
      seconds: 0,
      roundStartSeconds: 0,
      ttsEnabled: true,
    }
    saveInterviewSession(session)
    ElMessage.success('AI 面试官已就位，开始面试')
    void router.push('/interview/chat')
  } catch {
    // 20007 配额用尽 / 20009 出题不足等已由请求拦截器提示
    void loadConfig()
  } finally {
    starting.value = false
  }
}

onMounted(() => {
  void loadConfig()
})
</script>

<template>
  <div class="page">
    <div class="page-header">
      <h1 class="page-title">AI模拟面试</h1>
      <p class="page-subtitle">配置你的面试参数，开始AI面试训练</p>
    </div>

    <div class="config-card" v-loading="loading">
      <div class="config-header">
        <h2><span class="title-emoji">🎯</span><span class="title-text">面试配置</span></h2>
        <p>选择适合你的面试方向和难度</p>
      </div>

      <!-- 技术方向 -->
      <div class="section-title"><span>📂</span><span>选择技术方向</span></div>
      <div class="direction-grid">
        <div
          v-for="subject in config?.subjects"
          :key="subject.subjectId"
          class="direction-item"
          :class="{ selected: selectedSubjectId === subject.subjectId }"
          @click="selectedSubjectId = subject.subjectId"
        >
          <div class="direction-icon">{{ subjectIcon(subject.subjectName) }}</div>
          <div class="direction-name">{{ subject.subjectName }}</div>
        </div>
        <div v-if="!loading && config?.subjects.length === 0" class="empty-tip">
          暂无可面试方向
        </div>
      </div>

      <!-- 面试难度 -->
      <div class="section-title"><span>📈</span><span>选择面试难度</span></div>
      <div class="difficulty-grid">
        <div
          v-for="item in DIFFICULTIES"
          :key="item.value"
          class="difficulty-item"
          :class="[item.cls, { selected: selectedDifficulty === item.value }]"
          @click="selectedDifficulty = item.value"
        >
          <div class="difficulty-header">
            <span class="difficulty-badge" :class="item.cls">{{ item.badge }}</span>
            <span class="difficulty-title">{{ item.title }}</span>
          </div>
          <p class="difficulty-desc">{{ item.desc }}</p>
        </div>
      </div>

      <!-- 面试设置 -->
      <div class="section-title"><span>⚙️</span><span>面试设置</span></div>
      <div class="settings-grid">
        <div class="setting-item">
          <span class="setting-label">面试题目数量</span>
          <div class="setting-control">
            <select v-model.number="selectedCount">
              <option
                v-for="count in config?.questionCountOptions ?? [3, 5, 8, 10, 15]"
                :key="count"
                :value="count"
              >
                {{ count }}题
              </option>
            </select>
          </div>
        </div>
        <div class="setting-item">
          <span class="setting-label">回答超时时间</span>
          <div class="setting-control">
            <span class="setting-fixed">{{ config?.timeoutMinutes ?? 5 }}分钟</span>
          </div>
        </div>
      </div>

      <!-- 今日配额 -->
      <div class="quota-info">
        <p v-if="!quotaExhausted">
          今日剩余AI面试次数：<strong>{{ config?.remainingCount ?? '–' }}</strong> / 5 次
        </p>
        <p v-else class="quota-empty">今日 AI 面试次数已用尽，明天 0 点重置</p>
      </div>

      <button
        class="start-btn"
        :disabled="starting || quotaExhausted || !config"
        @click="start"
      >
        {{ starting ? '正在初始化AI面试官...' : '🚀 开始AI面试' }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.page {
  max-width: 800px;
  margin: 0 auto;
  padding: 32px 16px 64px;
}
.page-header {
  margin-bottom: 24px;
}
.page-title {
  margin: 0 0 6px;
  font-size: 26px;
  font-weight: 700;
  color: var(--text-primary);
}
.page-subtitle {
  margin: 0;
  color: var(--text-secondary);
  font-size: 14px;
}

.config-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  padding: 32px;
  box-shadow: var(--shadow-sm, 0 2px 12px rgba(0, 0, 0, 0.04));
}
.config-header {
  text-align: center;
  margin-bottom: 28px;
}
.config-header h2 {
  margin: 0 0 8px;
  font-size: 24px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}
/* emoji 不参与渐变裁字（text-fill-color:transparent 会把彩色 emoji 也镂空成渐变轮廓） */
.config-header .title-emoji {
  -webkit-text-fill-color: initial;
  font-size: 22px;
}
.config-header .title-text {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  -webkit-background-clip: text;
  background-clip: text;
  -webkit-text-fill-color: transparent;
}
.config-header p {
  margin: 0;
  color: var(--text-secondary);
  font-size: 14px;
}

.section-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 14px;
}

/* 技术方向 */
.direction-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 28px;
}
.direction-item {
  padding: 18px 12px;
  border: 2px solid var(--border-color);
  border-radius: 12px;
  text-align: center;
  cursor: pointer;
  transition: all 0.2s ease;
}
.direction-item:hover {
  border-color: #667eea;
  transform: translateY(-2px);
}
.direction-item.selected {
  border-color: #409eff;
  background: rgba(64, 158, 255, 0.06);
}
.direction-icon {
  font-size: 30px;
  margin-bottom: 8px;
}
.direction-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-primary);
  line-height: 1.4;
}
.empty-tip {
  grid-column: 1 / -1;
  text-align: center;
  color: var(--text-secondary);
  padding: 24px 0;
}

/* 难度 */
.difficulty-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin-bottom: 28px;
}
.difficulty-item {
  padding: 18px;
  border: 2px solid var(--border-color);
  border-radius: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
}
.difficulty-item:hover {
  border-color: #667eea;
}
.difficulty-item.selected {
  border-color: #409eff;
  background: rgba(64, 158, 255, 0.06);
}
.difficulty-item.selected.easy {
  border-color: #67c23a;
  background: rgba(103, 194, 58, 0.06);
}
.difficulty-item.selected.medium {
  border-color: #e6a23c;
  background: rgba(230, 162, 60, 0.06);
}
.difficulty-item.selected.hard {
  border-color: #f56c6c;
  background: rgba(245, 108, 108, 0.06);
}
.difficulty-header {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}
.difficulty-badge {
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
}
.difficulty-badge.easy {
  background: rgba(103, 194, 58, 0.15);
  color: #67c23a;
}
.difficulty-badge.medium {
  background: rgba(230, 162, 60, 0.15);
  color: #e6a23c;
}
.difficulty-badge.hard {
  background: rgba(245, 108, 108, 0.15);
  color: #f56c6c;
}
.difficulty-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}
.difficulty-desc {
  margin: 0;
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.6;
}

/* 设置 */
.settings-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 14px;
  margin-bottom: 24px;
}
.setting-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px;
  background: var(--bg-secondary, rgba(0, 0, 0, 0.03));
  border-radius: 10px;
}
.setting-label {
  font-size: 14px;
  color: var(--text-primary);
}
.setting-control select {
  padding: 8px 30px 8px 12px;
  border: 1px solid var(--border-color);
  border-radius: 8px;
  font-size: 14px;
  background: var(--bg-primary);
  color: var(--text-primary);
  appearance: none;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='12' viewBox='0 0 12 12'%3E%3Cpath fill='%23909399' d='M6 8L1 3h10z'/%3E%3C/svg%3E");
  background-repeat: no-repeat;
  background-position: right 8px center;
}
.setting-fixed {
  display: inline-block;
  padding: 8px 12px;
  font-size: 14px;
  color: var(--text-secondary);
  background: var(--bg-primary);
  border: 1px dashed var(--border-color);
  border-radius: 8px;
}

/* 配额 */
.quota-info {
  text-align: center;
  padding: 14px;
  background: linear-gradient(135deg, rgba(64, 158, 255, 0.1) 0%, rgba(118, 75, 162, 0.1) 100%);
  border-radius: 10px;
  margin-bottom: 24px;
}
.quota-info p {
  margin: 0;
  font-size: 14px;
  color: var(--text-secondary);
}
.quota-info strong {
  color: #409eff;
  font-size: 18px;
}
.quota-info .quota-empty {
  color: #f56c6c;
  font-weight: 600;
}

/* 开始按钮 */
.start-btn {
  width: 100%;
  padding: 15px;
  font-size: 17px;
  font-weight: 600;
  color: #fff;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  border: none;
  border-radius: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
}
.start-btn:hover:not(:disabled) {
  transform: translateY(-2px);
  box-shadow: 0 6px 20px rgba(102, 126, 234, 0.4);
}
.start-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

@media (max-width: 768px) {
  .config-card {
    padding: 20px 16px;
  }
  .direction-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .difficulty-grid {
    grid-template-columns: 1fr;
  }
  .settings-grid {
    grid-template-columns: 1fr;
  }
}
</style>
