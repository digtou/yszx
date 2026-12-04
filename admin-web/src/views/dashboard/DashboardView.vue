<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import {
  getDashboardOverview,
  getQuestionDistribution,
  getRecentActivities,
  getUserGrowth,
  type ActivityRow,
  type DashboardOverview,
  type QuestionDistributionItem,
  type UserGrowthPoint,
} from '@/api/modules/dashboard'
import { formatDateTimeFull } from '@/utils/format'

/**
 * 数据看板（需求 §4.2；04 §5.2 A-D01~A-D04）：
 * 统计卡 4（近 7 天趋势文案）+ 快捷操作 3 + 用户增长折线（7/30/90 切换）
 * + 题目学科分布环形图 + 最近活动表（查看全部 → 操作日志）。
 * 指标/趋势后端缓存 5 分钟（D22），最近活动强实时。
 */
const router = useRouter()

// ---------- 统计卡（A-D01） ----------
const overview = ref<DashboardOverview | null>(null)
const overviewLoading = ref(false)

const CARDS = [
  { key: 'subject', icon: '🎓', tone: 'purple', label: '学科数量', countKey: 'subjectCount', trendKey: 'subjectTrend' },
  { key: 'question', icon: '📚', tone: 'green', label: '题目数量', countKey: 'questionCount', trendKey: 'questionTrend' },
  { key: 'user', icon: '👥', tone: 'blue', label: '注册用户', countKey: 'userCount', trendKey: 'userTrend' },
  { key: 'interview', icon: '🤖', tone: 'orange', label: 'AI面试次数', countKey: 'interviewCount', trendKey: 'interviewTrend' },
] as const

const cards = computed(() => {
  const o = overview.value
  if (!o) return []
  return CARDS.map((c) => ({
    ...c,
    value: o[c.countKey],
    trend: o[c.trendKey],
  }))
})

/** 趋势文案（已确认口径：近 7 天新增量） */
function trendText(trend: number): string {
  return trend > 0 ? `近 7 天 +${trend}` : '近 7 天 0 新增'
}

// ---------- 快捷操作（需求 §4.2） ----------
function goRoutes(): void {
  void router.push('/content/routes')
}
function createRoute(): void {
  sessionStorage.setItem('adminRouteAction', 'create')
  void router.push('/content/routes')
}
function goCourses(): void {
  void router.push('/content/courses')
}

// ---------- 用户增长折线（A-D02） ----------
const range = ref<number>(7)
const growthPoints = ref<UserGrowthPoint[]>([])
const growthLoading = ref(false)
let lineChart: ReturnType<typeof echarts.init> | null = null

function renderLine(): void {
  if (!lineChart) return
  lineChart.setOption({
    grid: { left: 44, right: 16, top: 20, bottom: 30 },
    tooltip: {
      trigger: 'axis',
      valueFormatter: (value: number) => `${value} 人`,
      formatter: (params: Array<{ axisValue: string; data: number }>) => {
        const p = params[0]
        return `${p.axisValue}<br/>新增注册 <b>${p.data}</b> 人`
      },
    },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: growthPoints.value.map((p) => p.date.slice(5)),
      axisLine: { lineStyle: { color: '#dcdfe6' } },
      axisLabel: { color: '#909399', fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { color: '#909399', fontSize: 11 },
      splitLine: { lineStyle: { color: '#f0f0f0' } },
    },
    series: [
      {
        type: 'line',
        smooth: true,
        symbol: 'circle',
        symbolSize: 6,
        showSymbol: growthPoints.value.length <= 7,
        lineStyle: { width: 2.5, color: '#667eea' },
        itemStyle: { color: '#667eea', borderColor: '#fff', borderWidth: 2 },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(102,126,234,0.28)' },
            { offset: 1, color: 'rgba(118,75,162,0.02)' },
          ]),
        },
        data: growthPoints.value.map((p) => p.count),
      },
    ],
  }, true)
}

// ---------- 题目学科分布（A-D03） ----------
const distribution = ref<QuestionDistributionItem[]>([])
const distributionLoaded = ref(false)
let pieChart: ReturnType<typeof echarts.init> | null = null

/** 与原型一致的 8 色环 */
const PIE_COLORS = ['#667eea', '#43e97b', '#fa709a', '#fee140', '#a8edea', '#4facfe', '#f56c6c', '#a78bfa']

function renderPie(): void {
  if (!pieChart) return
  const data = distribution.value.map((item) => ({
    name: item.subjectName || '其他',
    value: item.count,
  }))
  const countByName = new Map(data.map((d) => [d.name, d.value]))
  pieChart.setOption({
    color: PIE_COLORS,
    tooltip: { trigger: 'item', formatter: '{b}<br/><b>{c}</b> 题（{d}%）' },
    legend: {
      type: 'scroll',
      orient: 'horizontal',
      bottom: 0,
      textStyle: { fontSize: 11, color: '#606266' },
      formatter: (name: string) => `${name}  ${countByName.get(name) ?? 0}`,
    },
    series: [
      {
        type: 'pie',
        radius: ['44%', '70%'],
        center: ['50%', '42%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        label: { show: false },
        emphasis: {
          scaleSize: 4,
          label: { show: true, formatter: '{b}\n{c} 题', fontSize: 12, fontWeight: 600 },
        },
        data,
      },
    ],
  }, true)
}

// ---------- 最近活动（A-D04） ----------
const activities = ref<ActivityRow[]>([])
const activityLoading = ref(false)

function actionTagType(action: string): 'success' | 'primary' | 'warning' | 'danger' | 'info' {
  if (action === '新增') return 'success'
  if (action === '修改') return 'primary'
  if (action === '删除') return 'danger'
  if (action === '禁用启用') return 'warning'
  return 'info' // 登录 / 登出 / 导出 / 其他
}

// ---------- 加载 ----------
async function loadOverview(): Promise<void> {
  overviewLoading.value = true
  try {
    overview.value = await getDashboardOverview()
  } finally {
    overviewLoading.value = false
  }
}

async function loadGrowth(): Promise<void> {
  growthLoading.value = true
  try {
    const data = await getUserGrowth(range.value as 7 | 30 | 90)
    growthPoints.value = data.points
    renderLine()
  } finally {
    growthLoading.value = false
  }
}

async function loadDistribution(): Promise<void> {
  try {
    const data = await getQuestionDistribution()
    distribution.value = data.items
    renderPie()
  } finally {
    distributionLoaded.value = true
  }
}

async function loadActivities(): Promise<void> {
  activityLoading.value = true
  try {
    const pageData = await getRecentActivities(1, 8)
    activities.value = pageData.list
  } finally {
    activityLoading.value = false
  }
}

watch(range, () => {
  void loadGrowth()
})

function handleResize(): void {
  lineChart?.resize()
  pieChart?.resize()
}

onMounted(async () => {
  await nextTick()
  const lineEl = document.getElementById('growthChart')
  const pieEl = document.getElementById('distributionChart')
  if (lineEl) lineChart = echarts.init(lineEl)
  if (pieEl) pieChart = echarts.init(pieEl)
  window.addEventListener('resize', handleResize)
  void Promise.all([loadOverview(), loadGrowth(), loadDistribution(), loadActivities()])
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  lineChart?.dispose()
  pieChart?.dispose()
  lineChart = null
  pieChart = null
})
</script>

<template>
  <div class="dashboard">
    <!-- 统计卡片 -->
    <div v-loading="overviewLoading" class="stat-grid">
      <div v-for="card in cards" :key="card.key" class="stat-card">
        <div class="stat-icon" :class="card.tone">{{ card.icon }}</div>
        <div class="stat-info">
          <h3>{{ card.value ?? '--' }}</h3>
          <p>{{ card.label }}</p>
          <div class="stat-trend" :class="{ up: card.trend > 0 }">
            {{ card.trend === undefined ? '--' : trendText(card.trend) }}
          </div>
        </div>
      </div>
      <div v-if="!overviewLoading && cards.length === 0" class="stat-placeholder">统计数据加载中…</div>
    </div>

    <!-- 快捷操作 -->
    <div class="quick-actions">
      <el-button v-permission="'route:view'" type="primary" @click="goRoutes">
        🗺️ 管理学习路线
      </el-button>
      <el-button v-permission="'route:view'" @click="createRoute">➕ 创建新路线</el-button>
      <el-button v-permission="'course:view'" @click="goCourses">🎬 B站课程库</el-button>
    </div>

    <!-- 图表区域 -->
    <el-row :gutter="16">
      <el-col :xs="24" :lg="16">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span class="card-title">用户增长趋势</span>
              <el-radio-group v-model="range" size="small">
                <el-radio-button :value="7">7天</el-radio-button>
                <el-radio-button :value="30">30天</el-radio-button>
                <el-radio-button :value="90">90天</el-radio-button>
              </el-radio-group>
            </div>
          </template>
          <div v-loading="growthLoading" class="chart-box">
            <div id="growthChart" class="chart-canvas"></div>
          </div>
        </el-card>
      </el-col>
      <el-col :xs="24" :lg="8">
        <el-card shadow="never">
          <template #header><span class="card-title">题目学科分布</span></template>
          <div class="chart-box">
            <div id="distributionChart" class="chart-canvas"></div>
            <el-empty
              v-if="distributionLoaded && distribution.length === 0"
              class="chart-empty"
              description="暂无题目数据"
            />
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 最近活动 -->
    <el-card shadow="never" class="activity-card">
      <template #header>
        <div class="card-header">
          <span class="card-title">最近活动</span>
          <el-button link type="primary" @click="router.push('/system/logs')">查看全部</el-button>
        </div>
      </template>
      <el-table
        v-loading="activityLoading"
        :data="activities"
        size="large"
        class="activity-table"
      >
        <el-table-column label="用户" min-width="140">
          <template #default="{ row }">
            <div class="user-cell">
              <span class="user-avatar">{{ (row.username || '?').charAt(0) }}</span>
              <span>{{ row.username }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-tag :type="actionTagType(row.action)" effect="light" round>
              {{ row.action }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="详情" min-width="320" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.targetType }}：{{ row.targetName }}
          </template>
        </el-table-column>
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ formatDateTimeFull(row.createdAt) }}</template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无活动记录" :image-size="80" />
        </template>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ---------- 统计卡片 ---------- */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  min-height: 96px;
}
.stat-card {
  background: #fff;
  border: 1px solid var(--el-border-color-lighter, #ebeef5);
  border-radius: 8px;
  padding: 20px;
  display: flex;
  align-items: center;
  gap: 16px;
  transition: box-shadow 0.2s ease;
}
.stat-card:hover {
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.06);
}
.stat-icon {
  width: 52px;
  height: 52px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  flex-shrink: 0;
}
.stat-icon.purple { background: rgba(102, 126, 234, 0.14); }
.stat-icon.green { background: rgba(67, 233, 123, 0.16); }
.stat-icon.blue { background: rgba(79, 172, 254, 0.14); }
.stat-icon.orange { background: rgba(250, 112, 154, 0.14); }
.stat-info h3 {
  margin: 0;
  font-size: 26px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--el-text-color-primary, #303133);
}
.stat-info p {
  margin: 4px 0 2px;
  font-size: 13px;
  color: var(--el-text-color-secondary, #909399);
}
.stat-trend {
  font-size: 12px;
  color: var(--el-text-color-secondary, #909399);
}
.stat-trend.up {
  color: #67c23a;
  font-weight: 600;
}
.stat-placeholder {
  grid-column: 1 / -1;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

/* ---------- 快捷操作 ---------- */
.quick-actions {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

/* ---------- 图表 ---------- */
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.card-title {
  font-weight: 600;
}
.chart-box {
  position: relative;
  height: 300px;
}
.chart-canvas {
  width: 100%;
  height: 100%;
}
.chart-empty {
  position: absolute;
  inset: 0;
  margin: auto;
}

/* ---------- 最近活动 ---------- */
.activity-card {
  margin-bottom: 4px;
}
.user-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}
.user-avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: linear-gradient(135deg, #667eea, #764ba2);
  color: #fff;
  font-size: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

@media (max-width: 1200px) {
  .stat-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
@media (max-width: 640px) {
  .stat-grid {
    grid-template-columns: 1fr;
  }
}
</style>
