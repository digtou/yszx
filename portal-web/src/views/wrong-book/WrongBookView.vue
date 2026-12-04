<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getWrongList,
  getWrongStats,
  markWrongMastered,
  removeWrong,
  type WrongBookItem,
  type WrongStats,
} from '@/api/modules/wrongBook'

/**
 * 错题本（需求 §3.6；04 §4.5 P-W01~P-W05）：
 * 统计卡四张 + 高频错题 Top3 + 筛选（状态/题型/近 N 天/排序）+ 错题卡片浏览
 * （错误等级徽章、纠正进度、你的答案/正确答案、重新做题/标记已掌握/移除错题）+
 * 勾选后底部滑出批量操作栏（批量标记已掌握/批量移除，均二次确认）。
 * 「重新做题」携带题目 id 跳转练习页错题重做模式。
 */
const router = useRouter()

const stats = ref<WrongStats | null>(null)
const items = ref<WrongBookItem[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const loading = ref(false)

const statusFilter = ref<number | null>(null)
const typeFilter = ref<number | null>(null)
const daysFilter = ref<number | null>(null)
const sortFilter = ref<'recent' | 'count'>('recent')

const selectedIds = ref<number[]>([])

const TYPE_LABELS: Record<number, string> = { 1: '单选', 2: '多选', 3: '判断', 4: '简答' }

const STATUS_PILLS = [
  { label: '全部', value: null as number | null },
  { label: '待复习', value: 1 },
  { label: '已掌握', value: 2 },
]
const TYPE_PILLS = [
  { label: '全部', value: null as number | null },
  { label: '单选', value: 1 },
  { label: '多选', value: 2 },
  { label: '判断', value: 3 },
  { label: '简答', value: 4 },
]
const DAYS_PILLS = [
  { label: '全部', value: null as number | null },
  { label: '近7天', value: 7 },
  { label: '近30天', value: 30 },
]
const SORT_PILLS = [
  { label: '最近答错', value: 'recent' as const },
  { label: '错误次数', value: 'count' as const },
]

const selectedItems = computed(() =>
  items.value.filter((i) => selectedIds.value.includes(i.id)),
)

// ---------- 数据加载 ----------

async function loadStats(): Promise<void> {
  try {
    stats.value = await getWrongStats()
  } catch {
    // 错误提示已由请求拦截器给出
  }
}

async function loadList(): Promise<void> {
  loading.value = true
  try {
    const result = await getWrongList({
      status: statusFilter.value ?? undefined,
      type: typeFilter.value ?? undefined,
      days: daysFilter.value ?? undefined,
      sort: sortFilter.value,
      page: page.value,
      pageSize,
    })
    items.value = result.list
    total.value = result.total
    selectedIds.value = []
  } finally {
    loading.value = false
  }
}

async function reloadAll(): Promise<void> {
  await Promise.all([loadStats(), loadList()])
}

function applyFilter(): void {
  page.value = 1
  void loadList()
}

function changePage(next: number): void {
  page.value = next
  void loadList()
}

// ---------- 操作 ----------

/** 重新做题（单题 / Top3）：跳练习页错题重做模式 */
function redoWrong(questionIds: number[]): void {
  void router.push({ path: '/practice', query: { redo: questionIds.join(',') } })
}

async function markMastered(item: WrongBookItem): Promise<void> {
  try {
    await markWrongMastered(item.id)
    ElMessage.success('已标记为已掌握')
    await reloadAll()
  } catch {
    // 错误提示已由请求拦截器给出
  }
}

async function removeItem(item: WrongBookItem): Promise<void> {
  try {
    await ElMessageBox.confirm('确定移除这道错题吗？题目本身不会被删除。', '移除错题', {
      type: 'warning',
      confirmButtonText: '移除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await removeWrong(item.id)
    ElMessage.success('已移除错题')
    await reloadAll()
  } catch {
    // 错误提示已由请求拦截器给出
  }
}

function toggleSelect(id: number, checked: boolean): void {
  const set = new Set(selectedIds.value)
  if (checked) set.add(id)
    else set.delete(id)
  selectedIds.value = Array.from(set)
}

function onItemSelect(id: number, val: string | number | boolean): void {
  toggleSelect(id, val === true)
}

async function batchMastered(): Promise<void> {
  const markable = selectedItems.value.filter((i) => i.status === 1)
  if (markable.length === 0) {
    ElMessage.info('选中的错题均已是已掌握状态')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定将选中的 ${markable.length} 道错题标记为已掌握吗？`,
      '批量标记已掌握',
      { type: 'warning', confirmButtonText: '标记', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await Promise.all(markable.map((i) => markWrongMastered(i.id)))
    ElMessage.success(`已标记 ${markable.length} 道错题为已掌握`)
    await reloadAll()
  } catch {
    // 错误提示已由请求拦截器给出
  }
}

async function batchRemove(): Promise<void> {
  const n = selectedItems.value.length
  if (n === 0) return
  try {
    await ElMessageBox.confirm(
      `确定移除选中的 ${n} 道错题吗？错题记录将被删除，题目本身不受影响。`,
      '批量移除',
      { type: 'warning', confirmButtonText: '移除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await Promise.all(selectedItems.value.map((i) => removeWrong(i.id)))
    ElMessage.success(`已移除 ${n} 道错题`)
    await reloadAll()
  } catch {
    // 错误提示已由请求拦截器给出
  }
}

function clearSelection(): void {
  selectedIds.value = []
}

// ---------- 展示辅助 ----------

function errorLevel(errorCount: number): { label: string; cls: string } {
  if (errorCount >= 3) return { label: '高频易错', cls: 'lv-high' }
  if (errorCount === 2) return { label: '多次错误', cls: 'lv-mid' }
  return { label: '偶尔错误', cls: 'lv-low' }
}

function typeLabel(type: number): string {
  return TYPE_LABELS[type] ?? '未知'
}

function fmtTime(value: string | null): string {
  if (!value) return '—'
  return value.replace('T', ' ').slice(0, 16)
}

/** 答案展示：客观题把选项标识映射为「A. 选项文本」，其余原样（快照/参考答案） */
function formatAnswer(item: WrongBookItem, value: string | null): string {
  if (!value) return '—'
  if (item.options.length > 0) {
    const keys = value
      .split(',')
      .map((s) => s.trim().toUpperCase())
      .filter(Boolean)
    if (keys.length > 0 && keys.every((k) => item.options.some((o) => o.key.toUpperCase() === k))) {
      return keys
        .map((k) => {
          const opt = item.options.find((o) => o.key.toUpperCase() === k)
          return `${k}. ${opt?.text ?? ''}`
        })
        .join('；')
    }
  }
  return value
}

function correctedPercent(item: WrongBookItem): number {
  return Math.min(100, Math.round(((item.correctedCount ?? 0) / 3) * 100))
}

onMounted(() => {
  void reloadAll()
})
</script>

<template>
  <div class="page">
    <!-- 页头 -->
    <div class="page-header">
      <h1 class="page-title">错题本</h1>
      <p class="page-subtitle">智能归集错题，针对性突破薄弱环节</p>
    </div>

    <!-- 统计卡（P-W01） -->
    <div class="stat-grid">
      <div class="stat-card">
        <span class="stat-icon s-total">📚</span>
        <div class="stat-info">
          <div class="stat-value">{{ stats?.total ?? '–' }}</div>
          <div class="stat-label">错题总数</div>
        </div>
      </div>
      <div class="stat-card">
        <span class="stat-icon s-review">🔁</span>
        <div class="stat-info">
          <div class="stat-value">{{ stats?.toReviewCount ?? '–' }}</div>
          <div class="stat-label">待复习</div>
        </div>
      </div>
      <div class="stat-card">
        <span class="stat-icon s-mastered">✅</span>
        <div class="stat-info">
          <div class="stat-value">{{ stats?.masteredCount ?? '–' }}</div>
          <div class="stat-label">已掌握</div>
        </div>
      </div>
      <div class="stat-card">
        <span class="stat-icon s-rate">📈</span>
        <div class="stat-info">
          <div class="stat-value">{{ stats?.masteryRate ?? 0 }}%</div>
          <div class="stat-label">掌握率</div>
        </div>
      </div>
    </div>

    <!-- 高频错题 Top3（P-W01，可点入重做） -->
    <div v-if="(stats?.top3?.length ?? 0) > 0" class="top3-section">
      <div class="section-head">
        <h2 class="section-title">🔥 高频错题 Top3</h2>
        <span class="section-hint">错误次数最多的待复习错题，点击立即重做</span>
      </div>
      <div class="top3-grid">
        <button
          v-for="(top, idx) in stats?.top3 ?? []"
          :key="top.questionId"
          type="button"
          class="top3-card"
          @click="redoWrong([top.questionId])"
        >
          <span class="top3-rank" :class="`rank-${idx + 1}`">{{ idx + 1 }}</span>
          <span class="top3-content" :title="top.content">{{ top.content }}</span>
          <span class="top3-count">×{{ top.errorCount }}</span>
        </button>
      </div>
    </div>

    <!-- 筛选栏 -->
    <div class="filter-bar">
      <div class="filter-group">
        <span class="filter-label">状态</span>
        <button
          v-for="p in STATUS_PILLS"
          :key="`s-${p.label}`"
          type="button"
          class="filter-btn"
          :class="{ active: statusFilter === p.value }"
          @click="statusFilter = p.value; applyFilter()"
        >
          {{ p.label }}
        </button>
      </div>
      <div class="filter-group">
        <span class="filter-label">分类</span>
        <button
          v-for="p in TYPE_PILLS"
          :key="`t-${p.label}`"
          type="button"
          class="filter-btn"
          :class="{ active: typeFilter === p.value }"
          @click="typeFilter = p.value; applyFilter()"
        >
          {{ p.label }}
        </button>
      </div>
      <div class="filter-group">
        <span class="filter-label">时间</span>
        <button
          v-for="p in DAYS_PILLS"
          :key="`d-${p.label}`"
          type="button"
          class="filter-btn"
          :class="{ active: daysFilter === p.value }"
          @click="daysFilter = p.value; applyFilter()"
        >
          {{ p.label }}
        </button>
      </div>
      <div class="filter-group">
        <span class="filter-label">排序</span>
        <button
          v-for="p in SORT_PILLS"
          :key="`o-${p.label}`"
          type="button"
          class="filter-btn"
          :class="{ active: sortFilter === p.value }"
          @click="sortFilter = p.value; applyFilter()"
        >
          {{ p.label }}
        </button>
      </div>
    </div>

    <!-- 错题卡片列表（P-W02） -->
    <div v-loading="loading" class="wrong-list">
      <el-empty v-if="!loading && items.length === 0" description="暂无错题" />
      <div
        v-for="item in items"
        :key="item.id"
        class="wrong-card"
        :class="{ mastered: item.status === 2, selected: selectedIds.includes(item.id) }"
      >
        <el-checkbox
          :model-value="selectedIds.includes(item.id)"
          @change="onItemSelect(item.id, $event)"
        />
        <div class="wrong-main">
          <!-- 头部：错误等级徽章（含次数）+ 纠正进度（参考图四） -->
          <div class="wrong-top">
            <span class="level-badge" :class="errorLevel(item.errorCount).cls">
              ×{{ item.errorCount }}次 · {{ errorLevel(item.errorCount).label }}
            </span>
            <el-tag v-if="item.status === 2" type="success" size="small" effect="light">
              ✓ 已掌握
            </el-tag>
            <div v-else class="corrected-progress">
              <span class="mini-bar">
                <span class="mini-fill" :style="{ width: `${correctedPercent(item)}%` }" />
              </span>
              <span class="corrected-text">已纠正 {{ item.correctedCount ?? 0 }}/3 次</span>
            </div>
          </div>

          <!-- 题干 + 右侧分类/日期（参考图四） -->
          <div class="wrong-row">
            <span class="wrong-content" :title="item.content">{{ item.content }}</span>
            <span class="wrong-side">
              <span class="type-badge">{{ typeLabel(item.type) }}题</span>
              <span class="wrong-date">📅 {{ fmtTime(item.lastWrongAt) }}</span>
            </span>
          </div>

          <!-- 你的答案 / 正确答案（D4-8 快照，独立色块参考图四） -->
          <div class="answer-block">
            <div class="answer-caption">你的答案</div>
            <div class="answer-text your">{{ formatAnswer(item, item.userAnswer) }}</div>
          </div>
          <div class="answer-block">
            <div class="answer-caption">正确答案</div>
            <div class="answer-text correct">{{ formatAnswer(item, item.correctAnswer) }}</div>
          </div>

          <div v-if="item.options.length === 0" class="no-option-hint">
            此题暂无可选的答题选项，请自行复习
          </div>
          <div v-if="item.analysis" class="analysis-line">解析：{{ item.analysis }}</div>

          <!-- 操作：左对齐 + 虚线分隔（图四布局、图三分隔语言） -->
          <div class="wrong-actions">
            <el-button size="small" type="primary" @click="redoWrong([item.questionId])">
              重新做题
            </el-button>
            <el-button v-if="item.status === 1" size="small" @click="markMastered(item)">
              标记已掌握
            </el-button>
            <el-button size="small" @click="removeItem(item)">移除错题</el-button>
          </div>
        </div>
      </div>
    </div>

    <!-- 分页 -->
    <div v-if="total > pageSize" class="pagination-wrapper">
      <span class="pagination-info">共 {{ total }} 道错题</span>
      <el-pagination
        background
        layout="prev, pager, next"
        :total="total"
        :page-size="pageSize"
        :current-page="page"
        @current-change="changePage"
      />
    </div>

    <!-- 批量操作栏（勾选后底部滑出） -->
    <Transition name="slide-up">
      <div v-if="selectedIds.length > 0" class="batch-float">
        <span class="batch-count">已选择 <b>{{ selectedIds.length }}</b> 项</span>
        <el-button type="primary" @click="batchMastered">批量标记已掌握</el-button>
        <el-button type="danger" plain @click="batchRemove">批量移除</el-button>
        <el-button @click="clearSelection">取消选择</el-button>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.page {
  max-width: 1200px;
  margin: 0 auto;
  padding: 32px 16px 96px;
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

/* ---------- 统计卡 ---------- */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  margin-bottom: 24px;
}
.stat-card {
  display: flex;
  align-items: center;
  gap: 12px;
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  padding: 16px 18px;
}
.stat-icon {
  width: 44px;
  height: 44px;
  border-radius: 2px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  flex-shrink: 0;
}
.stat-icon.s-total {
  background: rgb(102 126 234 / 12%);
}
.stat-icon.s-review {
  background: rgb(243 156 18 / 14%);
}
.stat-icon.s-mastered {
  background: rgb(46 204 113 / 14%);
}
.stat-icon.s-rate {
  background: rgb(52 152 219 / 12%);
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

/* ---------- Top3 ---------- */
.top3-section {
  margin-bottom: 20px;
}
.section-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.section-title {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary);
}
.section-hint {
  font-size: 12px;
  color: var(--text-secondary);
}
.top3-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
}
.top3-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  cursor: pointer;
  text-align: left;
  transition: all 0.2s;
}
.top3-card:hover {
  border-color: var(--color-primary);
  box-shadow: 0 6px 16px rgb(102 126 234 / 12%);
  transform: translateY(-2px);
}
.top3-rank {
  width: 26px;
  height: 26px;
  border-radius: 2px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 700;
  color: #fff;
  background: #c0c4cc;
  flex-shrink: 0;
}
.top3-rank.rank-1 {
  background: #f56c6c;
}
.top3-rank.rank-2 {
  background: #e6a23c;
}
.top3-rank.rank-3 {
  background: var(--color-primary);
}
.top3-content {
  flex: 1;
  min-width: 0;
  font-size: 13px;
  color: var(--text-primary);
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.top3-count {
  flex-shrink: 0;
  font-size: 13px;
  font-weight: 700;
  color: #f56c6c;
}

/* ---------- 筛选 ---------- */
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 20px;
  align-items: center;
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 2px;
  padding: 12px 18px;
  margin-bottom: 16px;
}
.filter-group {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.filter-label {
  font-size: 13px;
  color: var(--text-secondary);
}
.filter-btn {
  padding: 5px 13px;
  border: 1px solid var(--border-color);
  border-radius: 2px;
  background: var(--bg-primary);
  color: var(--text-secondary);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s;
}
.filter-btn:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
}
.filter-btn.active {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: #fff;
}

/* ---------- 错题卡片 ---------- */
.wrong-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 220px;
}
.wrong-card {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-left: 4px solid #67c23a;
  border-radius: 2px;
  padding: 18px 20px;
  transition: all 0.2s;
}
.wrong-card:hover {
  box-shadow: 0 6px 18px rgb(0 0 0 / 6%);
}
.wrong-card.selected {
  border-color: var(--color-primary);
  background: rgb(102 126 234 / 3%);
}
.wrong-card.mastered {
  opacity: 0.66;
  background: var(--bg-section);
  border-left-color: #c0c4cc;
}
.wrong-card :deep(.el-checkbox) {
  margin-top: 2px;
}
.wrong-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

/* 头部：错误等级徽章 + 纠正进度（参考图四） */
.wrong-top {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.level-badge {
  padding: 2px 10px;
  border-radius: 2px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
  flex-shrink: 0;
}
.lv-high {
  background: rgb(245 108 108 / 12%);
  color: #f56c6c;
}
.lv-mid {
  background: rgb(230 162 60 / 14%);
  color: #e6a23c;
}
.lv-low {
  background: var(--bg-hover);
  color: var(--text-secondary);
}
.corrected-progress {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 10px;
}
.mini-bar {
  flex: 1;
  max-width: 260px;
  height: 6px;
  background: #eef1f5;
  border-radius: 2px;
  overflow: hidden;
  display: inline-block;
}
.mini-fill {
  display: block;
  height: 100%;
  background: linear-gradient(90deg, var(--color-primary), var(--color-primary-light));
  border-radius: inherit;
  transition: width 0.3s;
}
.corrected-text {
  font-size: 12px;
  color: var(--text-secondary);
  white-space: nowrap;
}

/* 题干 + 右侧分类/日期（参考图四） */
.wrong-row {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}
.wrong-content {
  flex: 1;
  min-width: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.6;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.wrong-side {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}
.type-badge {
  padding: 2px 10px;
  border-radius: 2px;
  font-size: 12px;
  background: rgb(102 126 234 / 10%);
  color: var(--color-primary);
  white-space: nowrap;
}
.wrong-date {
  font-size: 12px;
  color: var(--text-secondary);
  white-space: nowrap;
}

/* 答案独立色块（参考图四） */
.answer-block {
  background: var(--bg-section);
  border-radius: 2px;
  padding: 10px 14px;
}
.answer-caption {
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 4px;
}
.answer-text {
  font-size: 14px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}
.answer-text.your {
  color: #f56c6c;
}
.answer-text.correct {
  color: #67c23a;
}
.no-option-hint {
  font-size: 12px;
  color: var(--warning);
}
.analysis-line {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

/* 操作：左对齐 + 虚线分隔（图四布局、图三分隔语言） */
.wrong-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: flex-start;
  padding-top: 10px;
  border-top: 1px dashed var(--border-color);
}

/* ---------- 分页 ---------- */
.pagination-wrapper {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 20px;
  flex-wrap: wrap;
  gap: 12px;
}
.pagination-info {
  font-size: 14px;
  color: var(--text-secondary);
}

/* ---------- 批量操作浮栏 ---------- */
.batch-float {
  position: fixed;
  left: 50%;
  bottom: 28px;
  transform: translateX(-50%);
  z-index: 90;
  display: flex;
  align-items: center;
  gap: 12px;
  background: var(--text-primary);
  color: #fff;
  padding: 12px 20px;
  border-radius: 2px;
  box-shadow: 0 12px 32px rgb(0 0 0 / 25%);
}
.batch-count {
  font-size: 14px;
}
.batch-count b {
  color: var(--color-primary-light);
  font-size: 16px;
}
.batch-float :deep(.el-button + .el-button) {
  margin-left: 0;
}

.slide-up-enter-active,
.slide-up-leave-active {
  transition: all 0.25s ease;
}
.slide-up-enter-from,
.slide-up-leave-to {
  opacity: 0;
  bottom: 0;
}

/* ---------- 响应式 ---------- */
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .top3-grid {
    grid-template-columns: 1fr;
  }
  .wrong-row {
    flex-direction: column;
    align-items: flex-start;
    gap: 6px;
  }
  .batch-float {
    width: calc(100vw - 32px);
    justify-content: center;
    flex-wrap: wrap;
    border-radius: 2px;
  }
}
</style>
