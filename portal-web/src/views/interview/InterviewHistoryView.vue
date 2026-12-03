<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  getInterviewRecords,
  getInterviewStats,
  type InterviewRecordItem,
  type InterviewStats,
} from '@/api/modules/interview'
import { difficultyLabel, scoreClass } from './session'

/**
 * 面试记录（需求 §3.8.4；04 §4.7 P-I07/P-I08）：
 * 统计卡四张（总次数/平均分/最高分/累计时长）+ 记录列表（圆形得分、方向标题、
 * 日期时间、时长、题数、难度；操作 查看报告/再来一次）+ 页码分页。
 * 「再来一次」携带 subjectId/difficulty 预选进入配置页。
 */
const router = useRouter()

const stats = ref<InterviewStats | null>(null)
const items = ref<InterviewRecordItem[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const loading = ref(false)

const durationText = computed(() => {
  const seconds = stats.value?.totalDuration ?? 0
  if (seconds <= 0) return '0h'
  const hours = seconds / 3600
  return hours >= 1 ? `${hours.toFixed(1)}h` : `${Math.round(seconds / 60)}min`
})

function fmtTime(value: string): string {
  return value ? value.replace('T', ' ').slice(0, 16) : ''
}

function itemDuration(seconds: number | null | undefined): string {
  if (!seconds || seconds <= 0) return '–'
  if (seconds < 60) return `${seconds}秒`
  return `${Math.floor(seconds / 60)}分钟`
}

function viewReport(item: InterviewRecordItem): void {
  // 报告页参数是 reportId（interview_report.id），不是 recordId
  if (!item.reportId) return
  void router.push(`/interview/report?id=${item.reportId}`)
}

function retryAgain(item: InterviewRecordItem): void {
  void router.push({
    path: '/interview/config',
    query: { subjectId: item.subjectId, difficulty: item.difficulty },
  })
}

async function loadStats(): Promise<void> {
  try {
    stats.value = await getInterviewStats()
  } catch {
    /* 拦截器已提示 */
  }
}

async function loadList(): Promise<void> {
  loading.value = true
  try {
    const result = await getInterviewRecords({ page: page.value, pageSize })
    items.value = result.list
    total.value = result.total
  } catch {
    /* 拦截器已提示 */
  } finally {
    loading.value = false
  }
}

function changePage(next: number): void {
  if (next === page.value) return
  page.value = next
  void loadList()
}

onMounted(() => {
  void loadStats()
  void loadList()
})
</script>

<template>
  <div class="page">
    <div class="page-header">
      <h1 class="page-title">面试记录</h1>
      <p class="page-subtitle">查看历史面试，回顾成长历程</p>
    </div>

    <!-- 统计卡（P-I08） -->
    <div class="history-stats">
      <div class="stat-card">
        <span class="stat-icon s-total">🎤</span>
        <div class="stat-info">
          <div class="stat-value">{{ stats?.interviewTotal ?? '–' }}</div>
          <div class="stat-label">面试总次数</div>
        </div>
      </div>
      <div class="stat-card">
        <span class="stat-icon s-avg">📈</span>
        <div class="stat-info">
          <div class="stat-value">{{ stats ? Number(stats.avgScore).toFixed(1) : '–' }}</div>
          <div class="stat-label">平均分数</div>
        </div>
      </div>
      <div class="stat-card">
        <span class="stat-icon s-max">🏆</span>
        <div class="stat-info">
          <div class="stat-value">{{ stats ? Number(stats.maxScore).toFixed(1) : '–' }}</div>
          <div class="stat-label">最高分数</div>
        </div>
      </div>
      <div class="stat-card">
        <span class="stat-icon s-time">⏱️</span>
        <div class="stat-info">
          <div class="stat-value">{{ durationText }}</div>
          <div class="stat-label">累计时长</div>
        </div>
      </div>
    </div>

    <!-- 记录列表（P-I07） -->
    <div class="history-list" v-loading="loading">
      <div v-for="item in items" :key="item.recordId" class="history-card">
        <div
          class="history-score"
          :class="
            item.overallScore === null
              ? 'average'
              : scoreClass(Number(item.overallScore))
          "
        >
          <div class="score-value">
            {{ item.overallScore === null ? '–' : Number(item.overallScore).toFixed(1) }}
          </div>
          <div class="score-label">分</div>
        </div>
        <div class="history-info">
          <div class="history-title">{{ item.subjectName }}面试</div>
          <div class="history-meta">
            <span>📅 {{ fmtTime(item.completedAt) }}</span>
            <span>⏱️ {{ itemDuration(item.totalDuration) }}</span>
            <span>📝 {{ item.questionCount }}题</span>
            <span>📊 {{ difficultyLabel(item.difficulty) }}难度</span>
          </div>
        </div>
        <div class="history-actions">
          <button
            v-if="item.hasReport"
            class="btn btn-primary btn-sm"
            @click="viewReport(item)"
          >查看报告</button>
          <button class="btn btn-secondary btn-sm" @click="retryAgain(item)">再来一次</button>
        </div>
      </div>

      <div v-if="!loading && items.length === 0" class="empty-state">
        <div class="empty-icon">🎤</div>
        <div class="empty-title">暂无面试记录</div>
        <div class="empty-desc">完成一场 AI 模拟面试后，这里会留下你的成长轨迹</div>
        <button class="btn btn-primary" @click="router.push('/interview/config')">
          开始第一场面试
        </button>
      </div>
    </div>

    <!-- 分页 -->
    <div v-if="total > pageSize" class="pagination">
      <button class="page-btn" :disabled="page <= 1" @click="changePage(page - 1)">‹</button>
      <button
        v-for="p in Math.ceil(total / pageSize)"
        :key="p"
        class="page-btn"
        :class="{ active: p === page }"
        @click="changePage(p)"
      >{{ p }}</button>
      <button
        class="page-btn"
        :disabled="page >= Math.ceil(total / pageSize)"
        @click="changePage(page + 1)"
      >›</button>
    </div>
  </div>
</template>

<style scoped>
.page {
  max-width: 1000px;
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

/* 统计卡 */
.history-stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  margin-bottom: 28px;
}
.stat-card {
  display: flex;
  align-items: center;
  gap: 12px;
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 16px 18px;
}
.stat-icon {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
}
.stat-icon.s-total {
  background: rgba(64, 158, 255, 0.1);
}
.stat-icon.s-avg {
  background: rgba(103, 194, 58, 0.1);
}
.stat-icon.s-max {
  background: rgba(230, 162, 60, 0.1);
}
.stat-icon.s-time {
  background: rgba(118, 75, 162, 0.1);
}
.stat-value {
  font-size: 22px;
  font-weight: 700;
  color: var(--text-primary);
  line-height: 1.2;
}
.stat-label {
  font-size: 12px;
  color: var(--text-secondary);
  margin-top: 2px;
}

/* 记录卡片 */
.history-card {
  display: flex;
  align-items: center;
  gap: 20px;
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 14px;
  padding: 20px 24px;
  margin-bottom: 14px;
  transition: all 0.2s ease;
}
.history-card:hover {
  box-shadow: var(--shadow-md, 0 4px 16px rgba(0, 0, 0, 0.08));
  transform: translateX(4px);
}
.history-score {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.history-score.good {
  background: rgba(103, 194, 58, 0.1);
  color: #67c23a;
}
.history-score.medium {
  background: rgba(230, 162, 60, 0.1);
  color: #e6a23c;
}
.history-score.poor {
  background: rgba(245, 108, 108, 0.1);
  color: #f56c6c;
}
.history-score.average {
  background: rgba(230, 162, 60, 0.1);
  color: #e6a23c;
}
.score-value {
  font-size: 24px;
  font-weight: 700;
  line-height: 1.1;
}
.score-label {
  font-size: 11px;
}
.history-info {
  flex: 1;
  min-width: 0;
}
.history-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 8px;
}
.history-meta {
  display: flex;
  gap: 18px;
  font-size: 13px;
  color: var(--text-secondary);
  flex-wrap: wrap;
}
.history-meta span {
  display: flex;
  align-items: center;
  gap: 6px;
}
.history-actions {
  display: flex;
  gap: 10px;
  flex-shrink: 0;
}

/* 按钮 */
.btn {
  padding: 9px 18px;
  border-radius: 8px;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
  border: 1px solid transparent;
}
.btn-primary {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  color: #fff;
}
.btn-primary:hover {
  box-shadow: 0 4px 14px rgba(102, 126, 234, 0.4);
}
.btn-secondary {
  background: var(--bg-primary);
  border-color: var(--border-color);
  color: var(--text-regular, var(--text-primary));
}
.btn-secondary:hover {
  border-color: #409eff;
  color: #409eff;
}

/* 空态 */
.empty-state {
  text-align: center;
  padding: 56px 0;
  background: var(--bg-primary);
  border: 1px dashed var(--border-color);
  border-radius: 14px;
}
.empty-icon {
  font-size: 56px;
  margin-bottom: 16px;
}
.empty-title {
  font-size: 17px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 8px;
}
.empty-desc {
  color: var(--text-secondary);
  font-size: 14px;
  margin-bottom: 22px;
}

/* 分页 */
.pagination {
  display: flex;
  justify-content: center;
  gap: 8px;
  margin-top: 28px;
}
.page-btn {
  min-width: 34px;
  height: 34px;
  padding: 0 8px;
  border: 1px solid var(--border-color);
  border-radius: 8px;
  background: var(--bg-primary);
  color: var(--text-regular, var(--text-primary));
  font-size: 14px;
  cursor: pointer;
  transition: all 0.2s;
}
.page-btn:hover:not(:disabled):not(.active) {
  border-color: #409eff;
  color: #409eff;
}
.page-btn.active {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  border-color: transparent;
  color: #fff;
}
.page-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

@media (max-width: 768px) {
  .history-stats {
    grid-template-columns: repeat(2, 1fr);
  }
  .history-card {
    flex-wrap: wrap;
  }
  .history-actions {
    width: 100%;
    justify-content: flex-end;
  }
}
</style>
