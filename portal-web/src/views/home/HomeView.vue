<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  getHotStages,
  getLearningOverview,
  getPlatformStats,
  type HotStage,
  type LearningOverview,
  type PlatformStats,
} from '@/api/modules/home'
import { useUserStore } from '@/stores/user'

/**
 * 学员端首页（04 §4.2 P-H01~P-H03；原型 prototype/portal/index.html）。
 * 平台数据/热门阶段公开获取；「继续学习」仅登录后请求 P-H03 并展示。
 */

const router = useRouter()
const user = useUserStore()

// ---------- 数据 ----------
const stats = ref<PlatformStats | null>(null)
const hotStages = ref<HotStage[]>([])
const overview = ref<LearningOverview | null>(null)

/** 数字递增动画的展示值（原型 count-up 效果） */
const displayStats = reactive({
  studentCount: 0,
  questionCount: 0,
  interviewCount: 0,
  goodRate: 0,
})

/** 快速开始（原型文案与跳转；顺序已确认：规划路线 → 随机刷题 → 继续上次 → AI面试） */
const quickStarts = [
  { icon: '🗺️', title: '规划学习路线', desc: '根据方向定制专属学习路径', cls: 'qs-route', to: '/routes' },
  { icon: '🎲', title: '随机练习10题', desc: '随机抽取题目，检验知识储备', cls: 'qs-random', to: '/practice?mode=random' },
  { icon: '▶️', title: '继续上次学习', desc: '回到上次练习的位置继续刷题', cls: 'qs-continue', to: '/practice?continue=true' },
  { icon: '🤖', title: '开始AI面试', desc: 'AI面试官模拟真实面试场景', cls: 'qs-ai', to: '/interview/config' },
]

/** 核心功能（原型文案与跳转；顺序已确认：学习路线 → 题库 → 练习 → AI面试） */
const features = [
  { icon: '🗺️', title: '学习路线', desc: '9大学科方向，精选B站核心课程，从入门到就业体系化学习', to: '/routes' },
  { icon: '📚', title: '海量题库', desc: '覆盖Java、Python、前端、数据库等主流技术栈，持续更新', to: '/questions' },
  { icon: '✏️', title: '刷题练习', desc: '顺序刷题、随机刷题、模拟考试，多种模式', to: '/practice' },
  { icon: '🤖', title: 'AI模拟面试', desc: '真实模拟面试场景，AI面试官实时评分点评', to: '/interview/config' },
]

const aiFeatures = [
  '智能出题，千人千面',
  '实时评分，即时反馈',
  '面试报告，精准分析',
  '海量知识，持续更新',
]

/** 热门阶段卡片色板（杂志编辑风：朱砂/苔绿/赭黄/墨蓝淡染） */
const stageColors = ['#bf3b22', '#4a7c59', '#b07d2b', '#2a3f5f', '#8a5a44', '#5b6e4f', '#7d4a5c', '#46657a']

function stageColor(index: number): string {
  return stageColors[index % stageColors.length]
}

function stageChar(name: string): string {
  return name ? name.charAt(0) : '📚'
}

// ---------- 热门阶段折叠：默认展示前 3 排（桌面 4 列 = 12 个），点按展开 ----------
const HOT_COLLAPSE_COUNT = 12
const hotExpanded = ref(false)
const visibleHotStages = computed(() =>
  hotExpanded.value ? hotStages.value : hotStages.value.slice(0, HOT_COLLAPSE_COUNT),
)
const hiddenHotCount = computed(() =>
  Math.max(0, hotStages.value.length - HOT_COLLAPSE_COUNT),
)

// ---------- 近 7 天柱状图 ----------
const trendMax = computed(() => {
  const counts = overview.value?.weekTrend.map((d) => d.count) ?? [0]
  return Math.max(1, ...counts)
})

function barHeight(count: number): number {
  return Math.max((count / trendMax.value) * 100, 6)
}

function trendLabel(date: string): string {
  return date.slice(5) // yyyy-MM-dd → MM-dd
}

// ---------- 数字递增动画（原型 count-up，ease-out cubic） ----------
function animateStats(target: PlatformStats): void {
  const duration = 1200
  const start = performance.now()
  const from = { ...displayStats }
  function step(ts: number): void {
    const p = Math.min((ts - start) / duration, 1)
    const eased = 1 - Math.pow(1 - p, 3)
    displayStats.studentCount = Math.floor(from.studentCount + (target.studentCount - from.studentCount) * eased)
    displayStats.questionCount = Math.floor(from.questionCount + (target.questionCount - from.questionCount) * eased)
    displayStats.interviewCount = Math.floor(from.interviewCount + (target.interviewCount - from.interviewCount) * eased)
    displayStats.goodRate = Math.floor(from.goodRate + (target.goodRate - from.goodRate) * eased)
    if (p < 1) {
      requestAnimationFrame(step)
    } else {
      Object.assign(displayStats, target)
    }
  }
  requestAnimationFrame(step)
}

onMounted(async () => {
  const [platformStats, stages] = await Promise.all([
    getPlatformStats().catch(() => null),
    getHotStages().catch(() => [] as HotStage[]),
  ])
  stats.value = platformStats
  hotStages.value = stages
  if (platformStats) {
    animateStats(platformStats)
  }
  if (user.isLoggedIn) {
    overview.value = await getLearningOverview().catch(() => null)
  }
})
</script>

<template>
  <div class="home">
    <!-- Hero -->
    <section class="hero-section">
      <div class="hero-content container">
        <span class="kicker hero-kicker">Student Edition · 学员版</span>
        <h1 class="hero-title">AI赋能的智能面试训练平台</h1>
        <p class="hero-subtitle">海量题库 × AI面试官 × 智能分析，助你轻松拿Offer</p>

        <div class="hero-actions">
          <button class="hero-btn hero-btn-secondary" @click="router.push('/questions')">海量题库</button>
          <button class="hero-btn hero-btn-primary" @click="router.push('/interview/config')">开始AI面试</button>
        </div>

        <div class="hero-stats">
          <div class="stat-item">
            <div class="stat-number">{{ displayStats.questionCount.toLocaleString() }}</div>
            <div class="stat-label">精选面试题</div>
          </div>
          <div class="stat-item">
            <div class="stat-number">{{ displayStats.studentCount.toLocaleString() }}</div>
            <div class="stat-label">注册学员</div>
          </div>
          <div class="stat-item">
            <div class="stat-number">{{ displayStats.interviewCount.toLocaleString() }}</div>
            <div class="stat-label">AI面试次数</div>
          </div>
          <div class="stat-item">
            <div class="stat-number">{{ displayStats.goodRate }}<span class="suffix">%</span></div>
            <div class="stat-label">好评率</div>
          </div>
        </div>
      </div>
    </section>

    <!-- 快速开始 -->
    <section class="quick-start-section">
      <div class="container">
        <div class="quick-start-bar">
          <div
            v-for="item in quickStarts"
            :key="item.title"
            class="quick-start-card"
            :class="item.cls"
            @click="router.push(item.to)"
          >
            <div class="qs-icon">{{ item.icon }}</div>
            <div class="qs-info">
              <h4>{{ item.title }}</h4>
              <p>{{ item.desc }}</p>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 核心功能 -->
    <section class="section">
      <div class="container">
        <div class="section-title">
          <span class="folio">§ 01</span>
          <h2>核心功能</h2>
          <p>全方位助力你的面试准备</p>
        </div>
        <div class="feature-grid">
          <div v-for="item in features" :key="item.title" class="feature-card" @click="router.push(item.to)">
            <div class="feature-icon">{{ item.icon }}</div>
            <h3>{{ item.title }}</h3>
            <p>{{ item.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- 继续学习（登录后展示，P-H03） -->
    <section v-if="user.isLoggedIn && overview" class="continue-section">
      <div class="container">
        <div class="section-title">
          <span class="folio">§ 02</span>
          <h2>继续学习</h2>
          <p>坚持每日练习，持续进步</p>
        </div>

        <div class="continue-grid">
          <!-- 学习统计 -->
          <div class="continue-card">
            <div class="card-header-custom">
              <h3>📊 学习统计</h3>
              <span class="card-link" @click="router.push('/profile')">查看全部 →</span>
            </div>
            <div class="stats-badges">
              <div class="stat-badge-item">
                <div class="badge-icon">🔥</div>
                <div class="badge-value streak-value">{{ overview.learningStats.consecutiveDays }}</div>
                <div class="badge-label">天连续学习</div>
              </div>
              <div class="stat-badge-item">
                <div class="badge-icon">🎯</div>
                <div class="badge-value accuracy-value">{{ overview.learningStats.accuracyRate }}</div>
                <div class="badge-label">% 正确率</div>
              </div>
              <div class="stat-badge-item">
                <div class="badge-icon">📝</div>
                <div class="badge-value total-value">{{ overview.learningStats.totalPracticeCount }}</div>
                <div class="badge-label">总练习数</div>
              </div>
            </div>
          </div>

          <!-- 近 7 天练习趋势 -->
          <div class="continue-card">
            <div class="card-header-custom">
              <h3>📈 近7天练习</h3>
              <span class="today-hint">今日已刷 <strong>{{ overview.todayCount }}</strong> 题</span>
            </div>
            <div class="chart-container">
              <div class="bar-chart">
                <div
                  v-for="(d, i) in overview.weekTrend"
                  :key="d.date"
                  class="bar-item"
                  :class="{ today: i === overview.weekTrend.length - 1 }"
                >
                  <div class="bar-wrapper">
                    <span class="bar-value">{{ d.count }}</span>
                    <div class="bar" :style="{ height: barHeight(d.count) + '%' }"></div>
                    <span class="bar-label">{{ trendLabel(d.date) }}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 热门阶段（P-H02） -->
    <section class="section hot-section">
      <div class="container">
        <div class="section-title">
          <span class="folio">§ 03</span>
          <h2>热门阶段</h2>
          <p>选择你的技术方向，开始学习</p>
        </div>
        <div v-if="hotStages.length" class="category-grid">
          <div
            v-for="(item, index) in visibleHotStages"
            :key="item.stageId"
            class="category-card"
            @click="router.push('/questions')"
          >
            <div
              class="category-icon"
              :style="{ background: `linear-gradient(135deg, ${stageColor(index)}20 0%, ${stageColor(index)}10 100%)` }"
            >
              {{ stageChar(item.subjectName) }}
            </div>
            <div class="category-info">
              <h4>{{ item.stageName }}</h4>
              <p>{{ item.questionCount }} 道题目</p>
            </div>
          </div>
        </div>
        <button
          v-if="hotStages.length > HOT_COLLAPSE_COUNT"
          type="button"
          class="hot-fold"
          @click="hotExpanded = !hotExpanded"
        >
          {{ hotExpanded ? '▴ 收起热门阶段' : `▾ 展开其余 ${hiddenHotCount} 个阶段` }}
        </button>
        <div v-if="!hotStages.length" class="hot-empty">阶段整理中，敬请期待</div>
      </div>
    </section>

    <!-- AI 面试介绍 -->
    <section class="ai-section">
      <div class="container">
        <div class="ai-content">
          <div class="ai-info">
            <span class="ai-badge">🤖 AI驱动</span>
            <h2>AI模拟面试官</h2>
            <p>
              基于RAG知识库和大语言模型，打造真实的面试体验。AI面试官会根据你的回答实时调整问题难度，并给出专业的评分和建议。
            </p>

            <div class="ai-features">
              <div v-for="f in aiFeatures" :key="f" class="ai-feature-item">
                <span>✓</span>
                <span>{{ f }}</span>
              </div>
            </div>

            <button class="hero-btn ai-cta" @click="router.push('/interview/config')">立即体验</button>
          </div>

          <div class="ai-demo">
            <div class="demo-header">
              <div class="demo-avatar">🤖</div>
              <div class="demo-title">
                <h4>AI面试官</h4>
                <p>正在面试中...</p>
              </div>
            </div>

            <div class="demo-chat">
              <div class="chat-message ai">
                你好，我是你的AI面试官。今天我们来进行一场AI应用开发的面试，请问你有多少年的AI应用开发经验？
              </div>
              <div class="chat-message user">
                我有2年的AI应用开发经验，主要做RAG检索增强和Agent智能体项目。
              </div>
              <div class="chat-message ai">
                很好。那请问你对Spring的IoC和DI有什么理解？能举例说明吗？
              </div>
            </div>

            <div class="demo-input">
              <input type="text" placeholder="输入你的回答..." disabled />
              <button disabled>➤</button>
            </div>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.container {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 16px;
}

/* ==================== Hero：杂志封面故事 ==================== */
.hero-section {
  background:
    linear-gradient(to bottom, #fdfbf6 0%, #f4efe3 100%);
  padding: 88px 0 72px;
  color: var(--text-primary);
  text-align: center;
  position: relative;
  overflow: hidden;
  border-bottom: 1px solid var(--border-color);
}
.hero-section::before {
  /* 封面大字水印 */
  content: 'YUNSHU';
  position: absolute;
  top: 6px;
  right: -18px;
  font-family: var(--font-display);
  font-size: 150px;
  font-weight: 700;
  letter-spacing: 0.1em;
  color: rgb(23 21 15 / 4%);
  pointer-events: none;
  user-select: none;
}
.hero-content {
  position: relative;
  z-index: 1;
}
.hero-kicker {
  margin-bottom: 22px;
  animation: fadeInUp 0.7s ease;
}
.hero-title {
  font-family: var(--font-display);
  font-size: 54px;
  font-weight: 700;
  letter-spacing: 0.04em;
  line-height: 1.25;
  margin: 0 auto 18px;
  max-width: 860px;
  animation: fadeInUp 0.8s ease;
}
.hero-title::after {
  /* 标题下朱砂短线 */
  content: '';
  display: block;
  width: 72px;
  height: 4px;
  background: var(--color-primary);
  margin: 22px auto 0;
}
.hero-subtitle {
  font-size: 17px;
  letter-spacing: 0.24em;
  color: var(--text-secondary);
  margin: 20px 0 42px;
  animation: fadeInUp 0.8s ease 0.2s backwards;
}
.hero-actions {
  display: flex;
  gap: 16px;
  justify-content: center;
  animation: fadeInUp 0.8s ease 0.4s backwards;
}
.hero-btn {
  padding: 15px 38px;
  font-size: 15px;
  letter-spacing: 0.24em;
  border-radius: 2px;
  cursor: pointer;
  border: 1px solid var(--text-primary);
  transition: all 0.25s ease;
  font-family: var(--font-body);
}
.hero-btn-primary {
  background: var(--text-primary);
  color: #f4efe3;
}
.hero-btn-primary:hover {
  background: var(--color-primary);
  border-color: var(--color-primary);
  transform: translateY(-2px);
  box-shadow: 0 10px 24px rgb(191 59 34 / 30%);
}
.hero-btn-secondary {
  background: transparent;
  color: var(--text-primary);
}
.hero-btn-secondary:hover {
  background: var(--text-primary);
  color: #f4efe3;
  transform: translateY(-2px);
}
.hero-stats {
  display: flex;
  justify-content: center;
  gap: 0;
  margin-top: 64px;
  animation: fadeInUp 0.8s ease 0.6s backwards;
  border-top: 1px solid var(--border-color);
  border-bottom: 1px solid var(--border-color);
  max-width: 880px;
  margin-left: auto;
  margin-right: auto;
  padding: 26px 0;
}
.stat-item {
  text-align: center;
  flex: 1;
  border-left: 1px solid var(--border-color);
  padding: 0 24px;
}
.stat-item:first-child {
  border-left: none;
}
.stat-number {
  font-family: var(--font-display);
  font-size: 44px;
  font-weight: 700;
  margin-bottom: 8px;
  font-variant-numeric: oldstyle-nums;
}
.stat-number .suffix {
  font-size: 26px;
}
.stat-label {
  font-size: 13px;
  letter-spacing: 0.2em;
  color: var(--text-secondary);
}
@keyframes fadeInUp {
  from { opacity: 0; transform: translateY(30px); }
  to { opacity: 1; transform: translateY(0); }
}

/* ==================== 快速开始：稿件索引条 ==================== */
.quick-start-section {
  background: var(--bg-primary);
  padding: 40px 0;
  border-bottom: 1px solid var(--border-color);
}
.quick-start-bar {
  display: flex;
  gap: 16px;
  justify-content: center;
}
.quick-start-card {
  flex: 1;
  max-width: 360px;
  border: 1px solid var(--border-color);
  border-top: 3px solid var(--text-primary);
  border-radius: 2px;
  padding: 24px;
  display: flex;
  align-items: center;
  gap: 18px;
  cursor: pointer;
  transition: all 0.3s ease;
  position: relative;
  overflow: hidden;
  color: var(--text-primary);
  background: var(--bg-primary);
  text-align: left;
}
.quick-start-card:hover {
  transform: translateY(-4px);
  border-top-color: var(--color-primary);
  box-shadow: var(--shadow-lift);
}
.quick-start-card .qs-icon {
  width: 52px;
  height: 52px;
  background: var(--bg-section);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  flex-shrink: 0;
}
.quick-start-card .qs-info h4 {
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 700;
  margin: 0 0 4px;
  letter-spacing: 0.04em;
}
.quick-start-card .qs-info p {
  font-size: 13px;
  color: var(--text-secondary);
  margin: 0;
  line-height: 1.6;
}
/* 四张索引卡以顶部细线色区分（编辑部色板） */
.qs-random { border-top-color: #bf3b22; }
.qs-ai { border-top-color: #2a3f5f; }
.qs-continue { border-top-color: #4a7c59; }
.qs-route { border-top-color: #b07d2b; }

/* ==================== 通用 section：章节标题 ==================== */
.section {
  padding: 84px 0;
}
.section-title {
  text-align: center;
  margin-bottom: 52px;
}
.section-title .folio {
  display: block;
  font-family: var(--font-display);
  font-size: 14px;
  letter-spacing: 0.3em;
  color: var(--color-primary);
  margin-bottom: 12px;
}
.section-title h2 {
  font-family: var(--font-display);
  font-size: 34px;
  font-weight: 700;
  letter-spacing: 0.06em;
  color: var(--text-primary);
  margin: 0 0 14px;
  display: inline-block;
  position: relative;
  padding: 0 34px;
}
.section-title h2::before,
.section-title h2::after {
  /* 标题两侧发丝线 */
  content: '';
  position: absolute;
  top: 50%;
  width: 26px;
  height: 1px;
  background: var(--text-primary);
}
.section-title h2::before { left: 0; }
.section-title h2::after { right: 0; }
.section-title p {
  color: var(--text-secondary);
  font-size: 15px;
  letter-spacing: 0.16em;
  margin: 0;
}

/* ==================== 核心功能 ==================== */
.feature-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 20px;
}
.feature-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  padding: 34px 24px;
  text-align: center;
  transition: all 0.3s ease;
  cursor: pointer;
  position: relative;
}
.feature-card::before {
  /* 顶部朱砂细线，悬停加宽 */
  content: '';
  position: absolute;
  top: 0;
  left: 50%;
  transform: translateX(-50%);
  width: 0;
  height: 3px;
  background: var(--color-primary);
  transition: width 0.3s ease;
}
.feature-card:hover::before {
  width: 100%;
}
.feature-card:hover {
  transform: translateY(-6px);
  box-shadow: var(--shadow-lift);
}
.feature-icon {
  width: 68px;
  height: 68px;
  margin: 0 auto 20px;
  background: var(--bg-section);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 32px;
}
.feature-card h3 {
  font-family: var(--font-display);
  font-size: 19px;
  font-weight: 700;
  margin: 0 0 10px;
  letter-spacing: 0.05em;
  color: var(--text-primary);
}
.feature-card p {
  font-size: 13.5px;
  color: var(--text-secondary);
  line-height: 1.75;
  margin: 0;
}

/* ==================== 继续学习 ==================== */
.continue-section {
  background: var(--bg-section);
  padding: 64px 0;
  border-top: 1px solid var(--border-color);
  border-bottom: 1px solid var(--border-color);
}
.continue-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
}
.continue-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  padding: 28px;
  transition: all 0.3s ease;
}
.continue-card:hover {
  box-shadow: var(--shadow-paper);
}
.card-header-custom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
  border-bottom: 1px solid var(--border-color);
  padding-bottom: 14px;
}
.card-header-custom h3 {
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 0.05em;
  color: var(--text-primary);
  margin: 0;
}
.card-link {
  font-size: 13px;
  color: var(--color-primary);
  cursor: pointer;
  letter-spacing: 0.06em;
}
.card-link:hover {
  text-decoration: underline;
}
.today-hint {
  font-size: 13px;
  color: var(--text-secondary);
}
.today-hint strong {
  color: var(--color-primary);
  font-family: var(--font-display);
}
.stats-badges {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
}
.stat-badge-item {
  text-align: center;
  padding: 20px 12px;
  background: var(--bg-section);
  border: 1px solid var(--border-color);
  border-radius: 2px;
}
.stat-badge-item .badge-icon {
  font-size: 26px;
  margin-bottom: 8px;
}
.stat-badge-item .badge-value {
  font-family: var(--font-display);
  font-size: 26px;
  font-weight: 700;
  color: var(--text-primary);
}
.stat-badge-item .badge-value.streak-value { color: var(--color-primary); }
.stat-badge-item .badge-value.accuracy-value { color: var(--success); }
.stat-badge-item .badge-value.total-value { color: var(--text-primary); }
.stat-badge-item .badge-label {
  font-size: 12px;
  letter-spacing: 0.1em;
  color: var(--text-secondary);
  margin-top: 4px;
}

/* 柱状图 */
.chart-container {
  padding-top: 8px;
}
.bar-chart {
  display: flex;
  align-items: flex-end;
  gap: 12px;
  height: 140px;
  padding-bottom: 28px;
  position: relative;
  border-bottom: 1px solid var(--rule-strong);
}
.bar-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  height: 100%;
  justify-content: flex-end;
}
.bar-item .bar {
  width: 100%;
  max-width: 36px;
  border-radius: 1px 1px 0 0;
  background: var(--text-primary);
  transition: height 0.8s cubic-bezier(0.4, 0, 0.2, 1);
  min-height: 4px;
}
.bar-item .bar-label {
  font-size: 11px;
  color: var(--text-secondary);
  position: absolute;
  bottom: -24px;
  white-space: nowrap;
}
.bar-item .bar-value {
  font-family: var(--font-display);
  font-size: 11px;
  font-weight: 700;
  color: var(--text-secondary);
}
.bar-item .bar-wrapper {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 100%;
  height: 100%;
  justify-content: flex-end;
}
.bar-item.today .bar {
  background: var(--color-primary);
}
.bar-item.today .bar-value {
  color: var(--color-primary);
}

/* ==================== 热门阶段 ==================== */
.hot-section {
  background: var(--bg-section);
}
.category-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.category-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  padding: 22px;
  display: flex;
  align-items: center;
  gap: 14px;
  transition: all 0.3s ease;
  cursor: pointer;
}
.category-card:hover {
  transform: translateX(6px);
  border-color: var(--text-primary);
  box-shadow: var(--shadow-paper);
}
.category-icon {
  width: 54px;
  height: 54px;
  border: 1px solid var(--border-color);
  border-radius: 2px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: var(--font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--color-primary);
  flex-shrink: 0;
}
.category-info h4 {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 700;
  letter-spacing: 0.03em;
  color: var(--text-primary);
  margin: 0 0 4px;
}
.category-info p {
  font-size: 13px;
  color: var(--text-secondary);
  margin: 0;
}
.hot-empty {
  text-align: center;
  color: var(--text-secondary);
  padding: 40px 0;
  font-size: 14px;
  letter-spacing: 0.1em;
}
/* 热门阶段折叠/展开切换条 */
.hot-fold {
  display: block;
  width: 100%;
  margin-top: 16px;
  padding: 13px;
  border: 1px dashed var(--border-color);
  border-radius: 2px;
  background: var(--bg-primary);
  color: var(--color-primary);
  font-size: 13.5px;
  letter-spacing: 0.12em;
  cursor: pointer;
  transition: all 0.15s ease;
}
.hot-fold:hover {
  border-color: var(--color-primary);
  background: var(--bg-hover);
}

/* ==================== AI 面试介绍：墨色专题页 ==================== */
.ai-section {
  background:
    radial-gradient(ellipse at 80% 10%, rgb(191 59 34 / 16%) 0%, transparent 50%),
    var(--text-primary);
  padding: 88px 0;
  color: #f4efe3;
  position: relative;
}
.ai-section::after {
  content: '';
  position: absolute;
  inset: 0;
  pointer-events: none;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='160' height='160'%3E%3Cfilter id='n'%3E%3CfeTurbulence type='fractalNoise' baseFrequency='0.9' numOctaves='2' stitchTiles='stitch'/%3E%3C/filter%3E%3Crect width='100%25' height='100%25' filter='url(%23n)' opacity='0.06'/%3E%3C/svg%3E");
}
.ai-content {
  display: flex;
  align-items: center;
  gap: 60px;
  position: relative;
  z-index: 1;
}
.ai-info {
  flex: 1;
}
.ai-badge {
  display: inline-block;
  padding: 7px 18px;
  background: transparent;
  border: 1px solid rgb(244 239 227 / 35%);
  border-radius: 2px;
  font-size: 12px;
  letter-spacing: 0.24em;
  margin-bottom: 22px;
  color: var(--color-primary-light);
}
.ai-info h2 {
  font-family: var(--font-display);
  font-size: 38px;
  font-weight: 700;
  letter-spacing: 0.06em;
  margin: 0 0 18px;
}
.ai-info > p {
  font-size: 15.5px;
  color: #b7ae99;
  margin: 0 0 32px;
  line-height: 1.9;
}
.ai-features {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 16px;
  margin-bottom: 34px;
}
.ai-feature-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 14px;
  letter-spacing: 0.06em;
  color: #d8d0c0;
}
.ai-feature-item span:first-child {
  width: 24px;
  height: 24px;
  background: rgb(191 59 34 / 22%);
  border: 1px solid rgb(191 59 34 / 55%);
  border-radius: 2px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--color-primary-light);
  flex-shrink: 0;
}
.ai-cta {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #fdfbf6;
}
.ai-cta:hover {
  transform: translateY(-3px);
  box-shadow: 0 10px 26px rgb(191 59 34 / 45%);
}
.ai-demo {
  flex: 1;
  background: rgb(244 239 227 / 6%);
  border-radius: 2px;
  padding: 30px;
  border: 1px solid rgb(244 239 227 / 16%);
}
.demo-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 22px;
  border-bottom: 1px solid rgb(244 239 227 / 16%);
  padding-bottom: 16px;
}
.demo-avatar {
  width: 46px;
  height: 46px;
  background: var(--color-primary);
  border-radius: 2px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
}
.demo-title h4 {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 700;
  margin: 0;
  letter-spacing: 0.05em;
}
.demo-title p {
  font-size: 12px;
  letter-spacing: 0.14em;
  color: #a49b87;
  margin: 0;
}
.demo-chat {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.chat-message {
  max-width: 82%;
  padding: 12px 16px;
  border-radius: 2px;
  font-size: 14px;
  line-height: 1.7;
}
.chat-message.ai {
  background: rgb(244 239 227 / 12%);
  border-left: 2px solid var(--success);
}
.chat-message.user {
  background: rgb(191 59 34 / 24%);
  border-right: 2px solid var(--color-primary);
  align-self: flex-end;
}
.demo-input {
  margin-top: 18px;
  display: flex;
  gap: 10px;
}
.demo-input input {
  flex: 1;
  padding: 12px 16px;
  border-radius: 2px;
  border: 1px solid rgb(244 239 227 / 22%);
  background: rgb(244 239 227 / 8%);
  color: #f4efe3;
  font-size: 14px;
  outline: none;
}
.demo-input input::placeholder {
  color: rgb(244 239 227 / 45%);
}
.demo-input button {
  width: 44px;
  height: 44px;
  border-radius: 2px;
  border: none;
  background: var(--color-primary);
  color: #fff;
  font-size: 18px;
}

/* ==================== 响应式 ==================== */
@media (max-width: 900px) {
  .hero-title { font-size: 34px; }
  .hero-section::before { font-size: 90px; }
  .hero-stats { flex-wrap: wrap; gap: 20px 0; }
  .stat-item { flex: 1 1 40%; border-left: none; }
  .stat-number { font-size: 32px; }
  .quick-start-bar { flex-wrap: wrap; }
  .quick-start-card { min-width: calc(50% - 10px); }
  .feature-grid, .category-grid { grid-template-columns: repeat(2, 1fr); }
  .continue-grid { grid-template-columns: 1fr; }
  .ai-content { flex-direction: column; gap: 32px; }
  .ai-info h2 { font-size: 28px; }
}
@media (max-width: 560px) {
  .feature-grid, .category-grid { grid-template-columns: 1fr; }
  .quick-start-card { min-width: 100%; }
  .ai-features { grid-template-columns: 1fr; }
}
</style>
