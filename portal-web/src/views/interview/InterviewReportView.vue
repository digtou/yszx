<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getInterviewReport, type InterviewReport } from '@/api/modules/interview'
import { difficultyLabel, scoreClass } from './session'

/**
 * 面试报告（需求 §3.8.3；04 §4.7 P-I05，2026-12-03 UI 改版）：
 * 报告头（方向 + 难度 tag + 时间）→ 总分区（分级色环形图 + 2×2 指标块：
 * 回答准确度/面试时长/答题数量/相比上次）→ 评分口径说明条 → 6 维能力卡
 * （分级浅底 + 进度条）→ 优点/待提升（建议浅蓝块）→ 改进建议（蓝圆序号）→
 * 能力提升建议 3 卡 → 面试回放 → 一行三按钮（回放为主色）。
 * 口径：综合评分 = 已答主问题平均分（未答 0 分落行不计均分）；
 * 回答准确度 = 已答中得分 ≥6 分的题目占比。不提供下载/分享（B6）。
 */
const route = useRoute()
const router = useRouter()

const report = ref<InterviewReport | null>(null)
const loading = ref(true)

const reportId = computed(() => Number(route.query.id))

/** 分级色（全站一致：≥8 绿 / ≥6 橙 / <6 红） */
const RING_COLORS: Record<string, string> = {
  good: '#67c23a',
  medium: '#e6a23c',
  poor: '#f56c6c',
}

const scoreTone = computed(() => scoreClass(report.value?.overallScore ?? 0))
const ringColor = computed(() => RING_COLORS[scoreTone.value])

/** 综合评分环：0~10 分 → 圆环进度（周长 408，r=65） */
const ringOffset = computed(() => {
  const score = report.value?.overallScore ?? 0
  return 408 * (1 - Math.min(10, Math.max(0, score)) / 10)
})

/**
 * 回答准确度 = 已答主问题中得分 ≥6 分的题目占比（0~10 分制口径，评分说明条）。
 * 未作答题不参与。
 */
const accuracyText = computed(() => {
  const reviews = report.value?.questionReviews ?? []
  const answered = reviews.filter((r) => (r.studentAnswer ?? '').trim())
  if (answered.length === 0) return '0.0%'
  const passed = answered.filter((r) => r.score >= 6).length
  return `${((passed / answered.length) * 100).toFixed(1)}%`
})

const durationText = computed(() => {
  const seconds = report.value?.totalDuration ?? 0
  if (seconds <= 0) return '–'
  if (seconds < 60) return `${seconds}秒`
  return `${Math.max(1, Math.floor(seconds / 60))}分钟`
})

/** 报告头：方向 + 难度 tag + 时间 */
const directionText = computed(() => report.value?.subjectName ?? '')
const timeText = computed(() => fmtTime(report.value?.completedAt ?? ''))

/** 相比上次（P-I05 trendDelta；null 不展示） */
const trend = computed(() => {
  const delta = report.value?.trendDelta
  if (delta === null || delta === undefined) return null
  if (delta > 0) return { text: `↑ 提升${delta}分`, cls: 'trend-up' }
  if (delta < 0) return { text: `↓ 下降${Math.abs(delta)}分`, cls: 'trend-down' }
  return { text: '— 持平 0.0 分', cls: 'trend-same' }
})

function fmtTime(value: string): string {
  return value ? value.replace('T', ' ').slice(0, 16) : ''
}

function replay(): void {
  document.getElementById('replay')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function goHistory(): void {
  void router.push('/interview/history')
}

function retryAgain(): void {
  const r = report.value
  if (!r) {
    void router.push('/interview/config')
    return
  }
  void router.push({
    path: '/interview/config',
    query: { subjectId: r.subjectId, difficulty: r.difficulty },
  })
}

async function load(): Promise<void> {
  if (!reportId.value) {
    void router.replace('/interview/history')
    return
  }
  loading.value = true
  try {
    report.value = await getInterviewReport(reportId.value)
  } catch {
    // 10003 报告不存在等已由请求拦截器提示
    void router.replace('/interview/history')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <template v-if="report">
      <!-- 报告头 -->
      <div class="report-card header-card">
        <h1 class="report-title">📊 AI面试评估报告</h1>
        <div class="report-meta">
          <span class="meta-direction">{{ directionText }}</span>
          <span class="meta-diff-tag">{{ difficultyLabel(report.difficulty) }}难度</span>
          <span class="meta-time">· {{ timeText }}</span>
        </div>
      </div>

      <!-- 总分区 -->
      <div class="report-card score-card">
        <div class="score-ring">
          <svg width="160" height="160">
            <circle class="ring-bg" cx="80" cy="80" r="65" />
            <circle
              class="ring-fill"
              cx="80"
              cy="80"
              r="65"
              :style="{ strokeDashoffset: ringOffset, stroke: ringColor }"
            />
          </svg>
          <div class="ring-value">
            <div class="score-number" :style="{ color: ringColor }">
              {{ report.overallScore.toFixed(1) }}
            </div>
            <div class="ring-label">综合评分</div>
            <div class="ring-sub">满分 10 分</div>
          </div>
        </div>

        <div class="score-grid">
          <div class="score-cell">
            <div class="cell-label">回答准确度</div>
            <div class="cell-value">{{ accuracyText }}</div>
          </div>
          <div class="score-cell">
            <div class="cell-label">面试时长</div>
            <div class="cell-value">{{ durationText }}</div>
          </div>
          <div class="score-cell">
            <div class="cell-label">答题数量</div>
            <div class="cell-value">已答 {{ report.answeredCount }} / {{ report.questionCount }} 题</div>
          </div>
          <div v-if="trend" class="score-cell">
            <div class="cell-label">相比上次</div>
            <div class="cell-value score-trend" :class="trend.cls">{{ trend.text }}</div>
          </div>
        </div>
      </div>

      <!-- 评分口径说明 -->
      <div class="criteria-note">
        综合评分 = <strong>已答主问题</strong>的平均分（0~10 分制，保留 1 位小数）；
        回答准确度 = <strong>得分不低于 6 分的题目占比</strong>。
        开场自我介绍与追问<strong>不单独评分</strong>；自我介绍作为评分上下文参与「表达沟通」维度，
        追问的作答并入所属主问题的评分依据。未问到的主问题不计入评分；
        已抽出但未作答的记 0 分并给出评语，但<strong>不参与平均分</strong>。
      </div>

      <!-- 能力分析 -->
      <div class="report-card">
        <div class="section-title"><span>🎯</span><span>能力分析</span></div>
        <div class="dimension-grid">
          <div
            v-for="dim in report.dimensions"
            :key="dim.name"
            class="dimension-item"
            :class="scoreClass(dim.score)"
          >
            <div class="dimension-name">{{ dim.name }}</div>
            <div class="dimension-score">
              {{ dim.score }}<span class="dim-unit"> / 10</span>
            </div>
            <div class="dimension-bar">
              <div
                class="dimension-bar-fill"
                :style="{ width: Math.min(100, dim.score * 10) + '%' }"
              ></div>
            </div>
          </div>
        </div>
      </div>

      <!-- 优点 / 待提升 -->
      <div class="report-card">
        <div class="analysis-grid">
          <div class="analysis-card strengths">
            <h3>✓ 优点</h3>
            <div class="analysis-list">
              <div v-for="(item, index) in report.strengths" :key="index" class="analysis-item">
                <span class="icon">✅</span>
                <span>{{ item }}</span>
              </div>
              <div v-if="report.strengths.length === 0" class="analysis-empty">暂无</div>
            </div>
          </div>

          <div class="analysis-card weaknesses">
            <h3>✗ 待提升</h3>
            <div class="analysis-list">
              <div v-for="(item, index) in report.weaknesses" :key="index" class="weakness-wrapper">
                <div class="analysis-item">
                  <span class="icon">⚠️</span>
                  <span>{{ item.issue }}</span>
                </div>
                <div v-if="item.advice" class="weakness-advice">{{ item.advice }}</div>
              </div>
              <div v-if="report.weaknesses.length === 0" class="analysis-empty">暂无</div>
            </div>
          </div>
        </div>
      </div>

      <!-- 改进建议 -->
      <div class="report-card">
        <div class="section-title"><span>💡</span><span>改进建议</span></div>
        <div class="suggestion-list">
          <div v-for="(item, index) in report.suggestions" :key="index" class="suggestion-item">
            <span class="suggestion-index">{{ index + 1 }}</span>
            <span class="suggestion-text">{{ item }}</span>
          </div>
          <div v-if="report.suggestions.length === 0" class="analysis-empty">暂无</div>
        </div>
      </div>

      <!-- 能力提升建议 -->
      <div class="report-card">
        <div class="section-title"><span>🚀</span><span>能力提升建议</span></div>
        <div class="improvement-cards">
          <div v-for="(card, index) in report.improveCards" :key="index" class="improvement-card">
            <div class="card-icon">{{ ['📝', '🗺️', '🤖'][index] ?? '💡' }}</div>
            <h4>{{ card.title }}</h4>
            <p>{{ card.content }}</p>
          </div>
        </div>
      </div>

      <!-- 面试回放 -->
      <div id="replay" class="report-card">
        <div class="section-title"><span>🎬</span><span>面试回放</span></div>
        <div class="replay-list">
          <div v-for="review in report.questionReviews" :key="review.order" class="replay-item">
            <div class="replay-head">
              <span class="replay-order">第{{ review.order }}题</span>
              <span class="replay-score" :class="scoreClass(review.score)">
                {{ review.score }}分
              </span>
            </div>
            <div class="replay-question">{{ review.questionText }}</div>
            <div class="replay-answer">
              <span class="replay-label">你的作答：</span>
              <span v-if="review.studentAnswer">{{ review.studentAnswer }}</span>
              <span v-else class="replay-empty">（未作答）</span>
            </div>
            <div v-if="review.feedback" class="replay-feedback">
              <span class="replay-label">AI 评语：</span>
              <span>{{ review.feedback }}</span>
            </div>
          </div>
          <div v-if="report.questionReviews.length === 0" class="analysis-empty">暂无回放数据</div>
        </div>
      </div>

      <!-- 操作（一行三按钮，回放为主色） -->
      <div class="report-actions">
        <button class="btn-ghost" @click="goHistory">查看历史记录</button>
        <button class="btn-ghost" @click="retryAgain">再来一次</button>
        <button class="btn-primary" @click="replay">查看面试回放</button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.page {
  /* 与错题本等页面一致的 1200 宽，减少大屏两侧留白 */
  max-width: 1200px;
  margin: 0 auto;
  padding: 32px 16px 64px;
}
.report-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  padding: 28px 32px;
  margin-bottom: 18px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.03);
}

/* ---------- 报告头（左对齐） ---------- */
.header-card {
  padding-top: 24px;
}
.report-title {
  margin: 0 0 10px;
  font-size: 21px;
  font-weight: 700;
  color: var(--text-primary);
}
.report-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  font-size: 14px;
}
.meta-direction {
  color: var(--text-primary);
  font-weight: 600;
}
.meta-diff-tag {
  display: inline-block;
  padding: 2px 10px;
  background: var(--color-primary);
  color: #fff;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 600;
}
.meta-time {
  color: var(--text-secondary);
}

/* ---------- 总分区 ---------- */
.score-card {
  display: flex;
  align-items: center;
  gap: 48px;
}
.score-ring {
  position: relative;
  width: 160px;
  height: 160px;
  flex-shrink: 0;
}
.score-ring svg {
  transform: rotate(-90deg);
}
.ring-bg {
  fill: none;
  stroke: #eef0f4;
  stroke-width: 12;
}
.ring-fill {
  fill: none;
  stroke: #e6a23c;
  stroke-width: 12;
  stroke-linecap: round;
  stroke-dasharray: 408;
  transition: stroke-dashoffset 1s ease;
}
.ring-value {
  position: absolute;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  text-align: center;
}
.score-number {
  font-size: 46px;
  font-weight: 700;
  line-height: 1.1;
}
.ring-label {
  font-size: 14px;
  color: var(--text-primary);
  font-weight: 600;
  margin-top: 2px;
}
.ring-sub {
  font-size: 12px;
  color: var(--text-secondary);
}

.score-grid {
  flex: 1;
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 14px;
}
.score-cell {
  background: #f7f8fa;
  border-radius: 2px;
  padding: 16px 20px;
}
.cell-label {
  font-size: 13px;
  color: var(--text-secondary);
  margin-bottom: 6px;
}
.cell-value {
  font-size: 22px;
  font-weight: 700;
  color: var(--text-primary);
}
.score-trend.trend-up {
  color: #67c23a;
}
.score-trend.trend-down {
  color: #f56c6c;
}
.score-trend.trend-same {
  color: #e6a23c;
}

/* ---------- 评分口径说明条 ---------- */
.criteria-note {
  background: #f6efdf;
  border-left: 4px solid var(--color-primary);
  border-radius: 0 2px 2px 0;
  padding: 14px 18px;
  margin-bottom: 18px;
  font-size: 13px;
  line-height: 1.8;
  color: #606266;
}
.criteria-note strong {
  color: #303133;
  font-weight: 700;
}

/* ---------- 区块标题 ---------- */
.section-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 17px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: 20px;
}

/* ---------- 能力分析卡 ---------- */
.dimension-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
}
.dimension-item {
  border-radius: 2px;
  padding: 16px 18px;
  border: 1px solid transparent;
}
.dimension-item.good {
  background: #f3fbf6;
  border-color: #e5f6ea;
}
.dimension-item.medium {
  background: #fff9f0;
  border-color: #fdefdc;
}
.dimension-item.poor {
  background: #fef5f5;
  border-color: #fde3e3;
}
.dimension-name {
  font-size: 13px;
  color: var(--text-secondary);
  margin-bottom: 6px;
}
.dimension-score {
  font-size: 26px;
  font-weight: 700;
  line-height: 1.2;
  margin-bottom: 10px;
}
.dimension-item.good .dimension-score {
  color: #67c23a;
}
.dimension-item.medium .dimension-score {
  color: #e6a23c;
}
.dimension-item.poor .dimension-score {
  color: #f56c6c;
}
.dim-unit {
  font-size: 13px;
  font-weight: 500;
  color: #c0c4cc;
}
.dimension-bar {
  height: 8px;
  background: rgba(0, 0, 0, 0.05);
  border-radius: 4px;
  overflow: hidden;
}
.dimension-bar-fill {
  height: 100%;
  border-radius: 4px;
  transition: width 0.6s ease;
}
.dimension-item.good .dimension-bar-fill {
  background: #67c23a;
}
.dimension-item.medium .dimension-bar-fill {
  background: #e6a23c;
}
.dimension-item.poor .dimension-bar-fill {
  background: #f56c6c;
}

/* ---------- 优点 / 待提升 ---------- */
.analysis-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 20px;
}
.analysis-card {
  padding: 22px;
  border-radius: 2px;
}
.analysis-card.strengths {
  background: rgba(103, 194, 58, 0.06);
  border: 1px solid rgba(103, 194, 58, 0.22);
}
.analysis-card.weaknesses {
  background: rgba(245, 108, 108, 0.05);
  border: 1px solid rgba(245, 108, 108, 0.2);
}
.analysis-card h3 {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 700;
  margin: 0 0 16px;
}
.analysis-card.strengths h3 {
  color: #67c23a;
}
.analysis-card.weaknesses h3 {
  color: #f56c6c;
}
.analysis-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.analysis-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  font-size: 14px;
  line-height: 1.6;
  color: var(--text-regular, var(--text-primary));
}
.analysis-item .icon {
  flex-shrink: 0;
  margin-top: 2px;
}
.weakness-wrapper {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.weakness-advice {
  margin-left: 26px;
  background: #f6efdf;
  border-left: 3px solid var(--color-primary);
  border-radius: 0 2px 2px 0;
  padding: 8px 12px;
  font-size: 13px;
  line-height: 1.6;
  color: #909399;
}
.analysis-empty {
  font-size: 13px;
  color: var(--text-secondary);
}

/* ---------- 改进建议（灰底条 + 蓝圆序号） ---------- */
.suggestion-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.suggestion-item {
  display: flex;
  align-items: center;
  gap: 14px;
  background: #f5f7fa;
  border-radius: 2px;
  padding: 14px 18px;
}
.suggestion-index {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: var(--color-primary);
  color: #fff;
  font-size: 13px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.suggestion-text {
  font-size: 14px;
  line-height: 1.6;
  color: var(--text-regular, var(--text-primary));
}

/* ---------- 能力提升建议（左对齐） ---------- */
.improvement-cards {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}
.improvement-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  padding: 20px;
  text-align: left;
  transition: all 0.2s ease;
}
.improvement-card:hover {
  box-shadow: var(--shadow-md, 0 4px 16px rgba(0, 0, 0, 0.08));
  transform: translateY(-2px);
  border-color: var(--color-primary);
}
.improvement-card .card-icon {
  font-size: 30px;
  margin-bottom: 12px;
}
.improvement-card h4 {
  margin: 0 0 8px;
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
}
.improvement-card p {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.7;
}

/* ---------- 回放 ---------- */
.replay-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.replay-item {
  border: 1px solid var(--border-color);
  border-radius: 2px;
  padding: 16px 18px;
}
.replay-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.replay-order {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}
.replay-score {
  font-size: 13px;
  font-weight: 700;
  padding: 2px 10px;
  border-radius: 2px;
}
.replay-score.good {
  background: rgba(103, 194, 58, 0.12);
  color: #67c23a;
}
.replay-score.medium {
  background: rgba(230, 162, 60, 0.12);
  color: #e6a23c;
}
.replay-score.poor {
  background: rgba(245, 108, 108, 0.12);
  color: #f56c6c;
}
.replay-question {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary);
  line-height: 1.6;
  margin-bottom: 8px;
}
.replay-answer,
.replay-feedback {
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.7;
}
.replay-label {
  color: var(--text-primary);
  font-weight: 600;
}
.replay-empty {
  color: var(--text-secondary);
  font-style: italic;
}

/* ---------- 操作（一行三按钮） ---------- */
.report-actions {
  display: flex;
  justify-content: center;
  gap: 16px;
  margin-top: 6px;
}
.report-actions button {
  padding: 11px 28px;
  border-radius: 2px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
  border: 1px solid transparent;
}
.btn-ghost {
  background: var(--bg-primary);
  border-color: var(--border-color);
  color: var(--text-regular, var(--text-primary));
}
.btn-ghost:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
}
.btn-primary {
  background: var(--color-primary);
  color: #fff;
}
.btn-primary:hover {
  background: #66b1ff;
  box-shadow: 0 4px 14px rgba(64, 158, 255, 0.35);
}

@media (max-width: 640px) {
  .score-card {
    flex-direction: column;
    gap: 24px;
  }
  .score-grid {
    grid-template-columns: 1fr;
    width: 100%;
  }
  .analysis-grid,
  .dimension-grid,
  .improvement-cards {
    grid-template-columns: 1fr;
  }
  .report-card {
    padding: 22px 16px;
  }
  .report-actions {
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
