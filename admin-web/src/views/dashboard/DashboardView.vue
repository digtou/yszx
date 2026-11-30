<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'

/**
 * 数据看板（需求 §4.2）：统计卡 4 + 趋势折线图（7/30/90 天）+ 学科分布图 + 最近活动。
 *
 * 骨架阶段：卡片与图表容器已就位；数据接入 A-D01~A-D04 后填充（看板缓存 5 分钟，D22）。
 */
const router = useRouter()
const range = ref<'7' | '30' | '90'>('7')

const statCards = [
  { label: '学科数量', value: '--', trend: '--' },
  { label: '题目数量', value: '--', trend: '--' },
  { label: '注册用户', value: '--', trend: '--' },
  { label: 'AI面试次数', value: '--', trend: '--' },
]
</script>

<template>
  <div class="dashboard">
    <div class="stat-grid">
      <div v-for="card in statCards" :key="card.label" class="stat-card">
        <div class="stat-value">{{ card.value }}</div>
        <div class="stat-label">{{ card.label }}</div>
        <div class="stat-trend">{{ card.trend }}</div>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :span="16">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>用户增长趋势</span>
              <el-radio-group v-model="range" size="small">
                <el-radio-button value="7">7天</el-radio-button>
                <el-radio-button value="30">30天</el-radio-button>
                <el-radio-button value="90">90天</el-radio-button>
              </el-radio-group>
            </div>
          </template>
          <div class="chart-placeholder">📈 折线图占位 — 接入 A-D02 后使用 ECharts 渲染</div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="never">
          <template #header><span>题目学科分布</span></template>
          <div class="chart-placeholder">🥧 饼图占位 — 接入 A-D03 后使用 ECharts 渲染</div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="activity-card">
      <template #header>
        <div class="card-header">
          <span>最近活动</span>
          <el-button link type="primary" @click="router.push('/system/logs')">查看全部</el-button>
        </div>
      </template>
      <el-empty description="接入 A-D04 后展示最近活动（不缓存）" />
    </el-card>
  </div>
</template>

<style scoped>
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 16px;
}
.stat-card {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
}
.stat-value {
  font-size: 28px;
  font-weight: 700;
}
.stat-label {
  font-size: 13px;
  color: var(--text-secondary);
  margin: 4px 0;
}
.stat-trend {
  font-size: 12px;
  color: var(--color-primary);
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.chart-placeholder {
  height: 260px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--text-secondary);
  background: var(--bg-hover);
  border-radius: 6px;
}
.activity-card {
  margin-top: 16px;
}
</style>
