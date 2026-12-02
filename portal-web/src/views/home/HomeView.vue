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

/** 快速开始（原型文案与跳转） */
const quickStarts = [
  { icon: '🎲', title: '随机练习10题', desc: '随机抽取题目，检验知识储备', cls: 'qs-random', to: '/practice?mode=random' },
  { icon: '🤖', title: '开始AI面试', desc: 'AI面试官模拟真实面试场景', cls: 'qs-ai', to: '/interview/config' },
  { icon: '▶️', title: '继续上次学习', desc: '回到上次练习的位置继续刷题', cls: 'qs-continue', to: '/practice?continue=true' },
  { icon: '🗺️', title: '规划学习路线', desc: '根据方向定制专属学习路径', cls: 'qs-route', to: '/routes' },
]

/** 核心功能（原型文案与跳转） */
const features = [
  { icon: '📚', title: '海量题库', desc: '覆盖Java、Python、前端、数据库等主流技术栈，持续更新', to: '/questions' },
  { icon: '🤖', title: 'AI模拟面试', desc: '真实模拟面试场景，AI面试官实时评分点评', to: '/interview/config' },
  { icon: '✏️', title: '刷题练习', desc: '顺序刷题、随机刷题、模拟考试，多种模式', to: '/practice' },
  { icon: '🗺️', title: '学习路线', desc: '9大学科方向，精选B站核心课程，从入门到就业体系化学习', to: '/routes' },
]

const aiFeatures = [
  '智能出题，千人千面',
  '实时评分，即时反馈',
  '面试报告，精准分析',
  '海量知识，持续更新',
]

/** 热门阶段卡片渐变色板（原型 categoryGrid 取色） */
const stageColors = ['#667eea', '#f093fb', '#4facfe', '#43e97b', '#fa709a', '#fee140', '#a8edea', '#d299c2']

function stageColor(index: number): string {
  return stageColors[index % stageColors.length]
}

function stageChar(name: string): string {
  return name ? name.charAt(0) : '📚'
}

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
          <h2>热门阶段</h2>
          <p>选择你的技术方向，开始学习</p>
        </div>
        <div v-if="hotStages.length" class="category-grid">
          <div
            v-for="(item, index) in hotStages"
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
        <div v-else class="hot-empty">阶段整理中，敬请期待</div>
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

/* ---------- Hero ---------- */
.hero-section {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  padding: 80px 0;
  color: #fff;
  text-align: center;
  position: relative;
  overflow: hidden;
}
.hero-section::before {
  content: '';
  position: absolute;
  top: -50%;
  left: -50%;
  width: 200%;
  height: 200%;
  background: radial-gradient(circle, rgb(255 255 255 / 10%) 0%, transparent 60%);
  animation: pulse 8s ease-in-out infinite;
}
@keyframes pulse {
  0%, 100% { transform: scale(1); }
  50% { transform: scale(1.1); }
}
.hero-content {
  position: relative;
  z-index: 1;
}
.hero-title {
  font-size: 48px;
  font-weight: 700;
  margin: 0 0 16px;
  animation: fadeInUp 0.8s ease;
}
.hero-subtitle {
  font-size: 20px;
  opacity: 0.9;
  margin: 0 0 40px;
  animation: fadeInUp 0.8s ease 0.2s backwards;
}
.hero-actions {
  display: flex;
  gap: 16px;
  justify-content: center;
  animation: fadeInUp 0.8s ease 0.4s backwards;
}
.hero-btn {
  padding: 16px 32px;
  font-size: 16px;
  border-radius: 30px;
  cursor: pointer;
  border: none;
  transition: all 0.3s ease;
}
.hero-btn-primary {
  background: #fff;
  color: #667eea;
}
.hero-btn-primary:hover {
  transform: translateY(-3px);
  box-shadow: 0 8px 24px rgb(0 0 0 / 20%);
}
.hero-btn-secondary {
  background: rgb(255 255 255 / 20%);
  color: #fff;
  border: 2px solid #fff;
}
.hero-btn-secondary:hover {
  background: rgb(255 255 255 / 30%);
}
.hero-stats {
  display: flex;
  justify-content: center;
  gap: 60px;
  margin-top: 60px;
  animation: fadeInUp 0.8s ease 0.6s backwards;
}
.stat-item {
  text-align: center;
}
.stat-number {
  font-size: 42px;
  font-weight: 700;
  margin-bottom: 8px;
}
.stat-number .suffix {
  font-size: 26px;
}
.stat-label {
  font-size: 14px;
  opacity: 0.8;
}
@keyframes fadeInUp {
  from { opacity: 0; transform: translateY(30px); }
  to { opacity: 1; transform: translateY(0); }
}

/* ---------- 快速开始 ---------- */
.quick-start-section {
  background: #fff;
  padding: 40px 0;
  border-bottom: 1px solid var(--border-color);
}
.quick-start-bar {
  display: flex;
  gap: 20px;
  justify-content: center;
}
.quick-start-card {
  flex: 1;
  max-width: 360px;
  border-radius: 16px;
  padding: 28px 24px;
  display: flex;
  align-items: center;
  gap: 20px;
  cursor: pointer;
  transition: all 0.4s ease;
  position: relative;
  overflow: hidden;
  color: #fff;
  border: none;
  text-align: left;
}
.quick-start-card::after {
  content: '';
  position: absolute;
  top: 0;
  left: -100%;
  width: 100%;
  height: 100%;
  background: linear-gradient(90deg, rgb(255 255 255 / 15%), transparent);
  transition: left 0.5s ease;
}
.quick-start-card:hover::after {
  left: 100%;
}
.quick-start-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 12px 32px rgb(0 0 0 / 18%);
}
.quick-start-card .qs-icon {
  width: 56px;
  height: 56px;
  background: rgb(255 255 255 / 20%);
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28px;
  flex-shrink: 0;
}
.quick-start-card .qs-info h4 {
  font-size: 17px;
  font-weight: 600;
  margin: 0 0 4px;
}
.quick-start-card .qs-info p {
  font-size: 13px;
  opacity: 0.85;
  margin: 0;
}
.qs-random { background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); }
.qs-ai { background: linear-gradient(135deg, #f093fb 0%, #f5576c 100%); }
.qs-continue { background: linear-gradient(135deg, #4facfe 0%, #00f2fe 100%); }
.qs-route { background: linear-gradient(135deg, #43e97b 0%, #38f9d7 100%); }

/* ---------- 通用 section ---------- */
.section {
  padding: 80px 0;
}
.section-title {
  text-align: center;
  margin-bottom: 48px;
}
.section-title h2 {
  font-size: 32px;
  font-weight: 700;
  color: var(--text-primary);
  margin: 0 0 12px;
}
.section-title p {
  color: var(--text-secondary);
  font-size: 16px;
  margin: 0;
}

/* ---------- 核心功能 ---------- */
.feature-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 24px;
}
.feature-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  padding: 32px 24px;
  text-align: center;
  transition: all 0.3s ease;
  cursor: pointer;
}
.feature-card:hover {
  transform: translateY(-8px);
  box-shadow: 0 12px 32px rgb(0 0 0 / 10%);
}
.feature-icon {
  width: 72px;
  height: 72px;
  margin: 0 auto 20px;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  border-radius: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 36px;
}
.feature-card h3 {
  font-size: 18px;
  font-weight: 600;
  margin: 0 0 10px;
  color: var(--text-primary);
}
.feature-card p {
  font-size: 14px;
  color: var(--text-secondary);
  line-height: 1.6;
  margin: 0;
}

/* ---------- 继续学习 ---------- */
.continue-section {
  background: var(--bg-section);
  padding: 60px 0;
}
.continue-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
}
.continue-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  padding: 28px;
  transition: all 0.3s ease;
}
.continue-card:hover {
  box-shadow: 0 6px 20px rgb(0 0 0 / 8%);
}
.card-header-custom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
}
.card-header-custom h3 {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0;
}
.card-link {
  font-size: 13px;
  color: var(--color-primary);
  cursor: pointer;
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
}
.stats-badges {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}
.stat-badge-item {
  text-align: center;
  padding: 20px 12px;
  background: var(--bg-section);
  border-radius: 12px;
}
.stat-badge-item .badge-icon {
  font-size: 28px;
  margin-bottom: 8px;
}
.stat-badge-item .badge-value {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
}
.stat-badge-item .badge-value.streak-value { color: #f5576c; }
.stat-badge-item .badge-value.accuracy-value { color: var(--success); }
.stat-badge-item .badge-value.total-value { color: var(--color-primary); }
.stat-badge-item .badge-label {
  font-size: 12px;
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
  border-bottom: 1px solid var(--border-color);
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
  border-radius: 6px 6px 0 0;
  background: linear-gradient(180deg, #667eea 0%, #764ba2 100%);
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
  font-size: 11px;
  font-weight: 600;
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
  background: linear-gradient(180deg, #f093fb 0%, #f5576c 100%);
}
.bar-item.today .bar-value {
  color: #f5576c;
}

/* ---------- 热门阶段 ---------- */
.hot-section {
  background: var(--bg-section);
}
.category-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 20px;
}
.category-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 24px;
  display: flex;
  align-items: center;
  gap: 16px;
  transition: all 0.3s ease;
  cursor: pointer;
}
.category-card:hover {
  transform: translateX(8px);
  box-shadow: 0 6px 20px rgb(0 0 0 / 8%);
}
.category-icon {
  width: 56px;
  height: 56px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  font-weight: 700;
  color: var(--color-primary);
  flex-shrink: 0;
}
.category-info h4 {
  font-size: 16px;
  font-weight: 600;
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
}

/* ---------- AI 面试介绍 ---------- */
.ai-section {
  background: linear-gradient(135deg, #1a1a2e 0%, #16213e 100%);
  padding: 80px 0;
  color: #fff;
}
.ai-content {
  display: flex;
  align-items: center;
  gap: 60px;
}
.ai-info {
  flex: 1;
}
.ai-badge {
  display: inline-block;
  padding: 6px 16px;
  background: rgb(255 255 255 / 10%);
  border-radius: 20px;
  font-size: 13px;
  margin-bottom: 20px;
}
.ai-info h2 {
  font-size: 36px;
  font-weight: 700;
  margin: 0 0 16px;
}
.ai-info > p {
  font-size: 16px;
  opacity: 0.8;
  margin: 0 0 32px;
  line-height: 1.8;
}
.ai-features {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 16px;
  margin-bottom: 32px;
}
.ai-feature-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 14px;
}
.ai-feature-item span:first-child {
  width: 24px;
  height: 24px;
  background: rgb(103 194 58 / 20%);
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  flex-shrink: 0;
}
.ai-cta {
  background: #667eea;
  color: #fff;
}
.ai-cta:hover {
  transform: translateY(-3px);
  box-shadow: 0 8px 24px rgb(102 126 234 / 40%);
}
.ai-demo {
  flex: 1;
  background: rgb(255 255 255 / 5%);
  border-radius: 20px;
  padding: 32px;
  border: 1px solid rgb(255 255 255 / 10%);
}
.demo-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 24px;
}
.demo-avatar {
  width: 48px;
  height: 48px;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
}
.demo-title h4 {
  font-size: 16px;
  font-weight: 600;
  margin: 0;
}
.demo-title p {
  font-size: 12px;
  opacity: 0.7;
  margin: 0;
}
.demo-chat {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.chat-message {
  max-width: 80%;
  padding: 12px 16px;
  border-radius: 16px;
  font-size: 14px;
  line-height: 1.6;
}
.chat-message.ai {
  background: rgb(103 194 58 / 20%);
  border-bottom-left-radius: 4px;
}
.chat-message.user {
  background: rgb(64 158 255 / 30%);
  align-self: flex-end;
  border-bottom-right-radius: 4px;
}
.demo-input {
  margin-top: 20px;
  display: flex;
  gap: 12px;
}
.demo-input input {
  flex: 1;
  padding: 12px 16px;
  border-radius: 24px;
  border: none;
  background: rgb(255 255 255 / 10%);
  color: #fff;
  font-size: 14px;
  outline: none;
}
.demo-input input::placeholder {
  color: rgb(255 255 255 / 50%);
}
.demo-input button {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  border: none;
  background: var(--color-primary);
  color: #fff;
  font-size: 18px;
}

/* ---------- 响应式 ---------- */
@media (max-width: 900px) {
  .hero-title { font-size: 32px; }
  .hero-stats { gap: 24px; flex-wrap: wrap; }
  .stat-number { font-size: 30px; }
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
