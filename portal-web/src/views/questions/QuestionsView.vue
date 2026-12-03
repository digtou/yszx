<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  getQuestionDetail,
  getQuestionList,
  getSubjectStages,
  getSubjects,
  type PageResult,
  type PortalStage,
  type PortalSubject,
  type QuestionDetail,
  type QuestionListItem,
} from '@/api/modules/questions'

/**
 * 题库中心（需求 §3.4；04 §4.3 P-B01~P-B04）：
 * 三级浏览 学科 → 阶段 → 题目，左右分栏、右侧两个视图互斥切换。
 * 公开可浏览（D4-2）；「查看解析」经 P-B04 可选认证——登录后展示正确答案与解析。
 * 「开始练习」携带 scope 参数跳转刷题页（阶段出题 / 单题出题）。
 */
const router = useRouter()

const TYPE_LABELS: Record<number, string> = { 1: '单选', 2: '多选', 3: '判断', 4: '简答' }
const DIFFICULTY_LABELS: Record<number, string> = { 1: '简单', 2: '中等', 3: '困难' }

const subjects = ref<PortalSubject[]>([])
const subjectsLoaded = ref(false)
const selectedSubjectId = ref<number | null>(null)
const view = ref<'stages' | 'questions'>('stages')

const stages = ref<PortalStage[]>([])
const stagesLoaded = ref(false)
const selectedStage = ref<PortalStage | null>(null)

const typeFilter = ref<number | null>(null)
const difficultyFilter = ref<number | null>(null)
const keyword = ref('')
const page = ref(1)
const pageSize = 10
const questions = ref<PageResult<QuestionListItem> | null>(null)
const questionsLoading = ref(false)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<QuestionDetail | null>(null)

const selectedSubject = computed(
  () => subjects.value.find((s) => s.id === selectedSubjectId.value) ?? null,
)

let keywordTimer: number | null = null

// ---------- 数据加载 ----------

async function loadSubjects(): Promise<void> {
  try {
    subjects.value = await getSubjects()
    subjectsLoaded.value = true
    if (subjects.value.length > 0 && selectedSubjectId.value === null) {
      await selectSubject(subjects.value[0].id)
    }
  } catch {
    // 错误提示已由请求拦截器给出
  }
}

async function loadStages(): Promise<void> {
  if (selectedSubjectId.value === null) return
  stagesLoaded.value = false
  stages.value = []
  try {
    stages.value = await getSubjectStages(selectedSubjectId.value)
  } catch {
    // 错误提示已由请求拦截器给出
  } finally {
    stagesLoaded.value = true
  }
}

async function loadQuestions(): Promise<void> {
  if (!selectedStage.value) return
  questionsLoading.value = true
  try {
    questions.value = await getQuestionList({
      stageId: selectedStage.value.id,
      type: typeFilter.value ?? undefined,
      difficulty: difficultyFilter.value ?? undefined,
      keyword: keyword.value.trim() || undefined,
      page: page.value,
      pageSize,
    })
  } catch {
    // 错误提示已由请求拦截器给出
  } finally {
    questionsLoading.value = false
  }
}

// ---------- 视图切换 ----------

async function selectSubject(subjectId: number): Promise<void> {
  selectedSubjectId.value = subjectId
  view.value = 'stages'
  selectedStage.value = null
  await loadStages()
}

async function openStageQuestions(stage: PortalStage): Promise<void> {
  selectedStage.value = stage
  view.value = 'questions'
  typeFilter.value = null
  difficultyFilter.value = null
  keyword.value = ''
  page.value = 1
  await loadQuestions()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function backToStages(): void {
  view.value = 'stages'
  selectedStage.value = null
}

// ---------- 筛选与分页 ----------

function setTypeFilter(type: number | null): void {
  typeFilter.value = type
  page.value = 1
  void loadQuestions()
}

/** 难度按钮再点一次即取消（原型无「全部」按钮，切换式） */
function toggleDifficulty(level: number): void {
  difficultyFilter.value = difficultyFilter.value === level ? null : level
  page.value = 1
  void loadQuestions()
}

watch(keyword, () => {
  if (view.value !== 'questions') return
  if (keywordTimer !== null) window.clearTimeout(keywordTimer)
  keywordTimer = window.setTimeout(() => {
    page.value = 1
    void loadQuestions()
  }, 300)
})

function changePage(next: number): void {
  page.value = next
  void loadQuestions()
}

// ---------- 题目详情（查看解析） ----------

async function openDetail(questionId: number): Promise<void> {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getQuestionDetail(questionId)
  } catch {
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

/** 详情页选项正误：登录后经 answer 映射（单选=标识 / 多选=标识集合） */
function detailOptionClass(key: string): Record<string, boolean> {
  const d = detail.value
  if (!d?.answer || d.type === 3 || d.type === 4) return {}
  const correctSet = d.answer.split(',').filter(Boolean)
  return correctSet.includes(key) ? { correct: true } : {}
}

// ---------- 跳转练习 ----------

function startStagePractice(stageId: number): void {
  void router.push({ path: '/practice', query: { stageId } })
}

function startQuestionPractice(questionId: number): void {
  void router.push({ path: '/practice', query: questionId ? { questionId } : {} })
}

// ---------- 展示辅助 ----------

function typeLabel(type: number): string {
  return TYPE_LABELS[type] ?? '未知'
}

function difficultyLabel(level: number): string {
  return DIFFICULTY_LABELS[level] ?? '未知'
}

function questionNumber(index: number): number {
  return (page.value - 1) * pageSize + index + 1
}

onMounted(() => {
  void loadSubjects()
})
</script>

<template>
  <div class="page">
    <!-- 页头 -->
    <div class="page-header">
      <h1 class="page-title">题库中心</h1>
      <p class="page-subtitle">海量精选面试题，助你轻松备战</p>
    </div>

    <div class="catalog-layout">
      <!-- 左侧学科栏 -->
      <aside class="subject-sidebar">
        <div class="sidebar-card">
          <h3 class="sidebar-title">学科</h3>
          <div v-loading="!subjectsLoaded" class="subject-menu">
            <button
              v-for="subject in subjects"
              :key="subject.id"
              type="button"
              class="subject-item"
              :class="{ active: subject.id === selectedSubjectId }"
              @click="selectSubject(subject.id)"
            >
              <span class="subject-icon">{{ subject.icon }}</span>
              <span class="subject-name">{{ subject.name }}</span>
              <span class="subject-count">{{ subject.stageCount }}</span>
            </button>
          </div>
        </div>
      </aside>

      <!-- 主区域 -->
      <div class="catalog-main">
        <!-- 视图一：阶段列表 -->
        <template v-if="view === 'stages'">
          <div v-if="selectedSubject" class="view-header">
            <div class="view-head-left">
              <span class="view-icon">{{ selectedSubject.icon }}</span>
              <div class="view-head-text">
                <div class="view-title">{{ selectedSubject.name }}</div>
                <div class="view-subtitle">{{ selectedSubject.description || '' }}</div>
              </div>
            </div>
            <span class="view-count">共 {{ stages.length }} 个阶段</span>
          </div>

          <div v-loading="!stagesLoaded" class="stage-list">
            <div
              v-if="stagesLoaded && stages.length === 0"
              class="empty-state"
            >
              <div class="empty-icon">📭</div>
              <div class="empty-text">该学科暂无阶段，题目正在录入中</div>
            </div>
            <div v-for="stage in stages" :key="stage.id" class="stage-item">
              <div class="stage-info">
                <span class="stage-icon">{{ stage.icon || '📚' }}</span>
                <div>
                  <div class="stage-name">{{ stage.name }}</div>
                  <div class="stage-count">共 {{ stage.questionCount }} 题</div>
                </div>
              </div>
              <div class="stage-actions">
                <el-button size="small" @click="openStageQuestions(stage)">查看题目</el-button>
                <el-button
                  size="small"
                  type="primary"
                  @click="startStagePractice(stage.id)"
                >
                  开始练习
                </el-button>
              </div>
            </div>
          </div>
        </template>

        <!-- 视图二：题目列表 -->
        <template v-else-if="selectedStage">
          <div class="catalog-bar">
            <el-button size="small" @click="backToStages">‹ 返回阶段列表</el-button>
            <span class="catalog-path">
              {{ selectedSubject?.name }} / <strong>{{ selectedStage.name }}</strong>
            </span>
          </div>

          <!-- 工具栏 -->
          <div class="toolbar">
            <div class="filter-group">
              <button
                v-for="opt in [
                  { label: '全部', value: null },
                  { label: '单选', value: 1 },
                  { label: '多选', value: 2 },
                  { label: '判断', value: 3 },
                  { label: '简答', value: 4 },
                ]"
                :key="opt.label"
                type="button"
                class="filter-btn"
                :class="{ active: typeFilter === opt.value }"
                @click="setTypeFilter(opt.value as number | null)"
              >
                {{ opt.label }}
              </button>
            </div>
            <div class="toolbar-right">
              <div class="filter-group">
                <button
                  v-for="opt in [
                    { label: '简单', value: 1 },
                    { label: '中等', value: 2 },
                    { label: '困难', value: 3 },
                  ]"
                  :key="opt.label"
                  type="button"
                  class="filter-btn"
                  :class="{ active: difficultyFilter === opt.value }"
                  @click="toggleDifficulty(opt.value)"
                >
                  {{ opt.label }}
                </button>
              </div>
              <div class="search-box">
                <span>🔍</span>
                <input
                  v-model="keyword"
                  type="text"
                  placeholder="搜索题目关键词..."
                />
              </div>
            </div>
          </div>

          <!-- 题目列表 -->
          <div v-loading="questionsLoading" class="question-list">
            <div
              v-if="!questionsLoading && (questions?.list.length ?? 0) === 0"
              class="empty-state"
            >
              <div class="empty-icon">📝</div>
              <div class="empty-text">该阶段暂无题目，题目正在录入中</div>
            </div>
            <div
              v-for="(q, index) in questions?.list ?? []"
              :key="q.id"
              class="question-card"
            >
              <div class="question-header">
                <div class="question-main">
                  <div class="question-number">第 {{ questionNumber(index) }} 题</div>
                  <div class="question-content">{{ q.content }}</div>
                </div>
                <div class="question-badges">
                  <span class="badge badge-type">{{ typeLabel(q.type) }}</span>
                  <span class="badge" :class="`badge-d${q.difficulty}`">
                    {{ difficultyLabel(q.difficulty) }}
                  </span>
                </div>
              </div>
              <div class="question-meta">
                <span class="meta-item">📁 {{ q.stageName }}</span>
                <span class="meta-item">👥 {{ q.doneCount }} 人做过</span>
                <span v-if="q.doneCount > 0" class="meta-item">
                  ✓ 正确率 {{ q.accuracyRate }}%
                </span>
                <span v-else class="meta-item">✓ 暂无作答数据</span>
                <span class="question-tags">
                  <span v-for="tag in q.tags" :key="tag" class="tag">{{ tag }}</span>
                </span>
              </div>
              <div class="question-actions">
                <el-button size="small" @click="openDetail(q.id)">查看解析</el-button>
                <el-button size="small" type="primary" @click="startQuestionPractice(q.id)">
                  开始练习
                </el-button>
              </div>
            </div>
          </div>

          <!-- 分页 -->
          <div v-if="(questions?.total ?? 0) > 0" class="pagination-wrapper">
            <span class="pagination-info">共 {{ questions?.total ?? 0 }} 道题目</span>
            <el-pagination
              background
              layout="prev, pager, next"
              :total="questions?.total ?? 0"
              :page-size="pageSize"
              :current-page="page"
              @current-change="changePage"
            />
          </div>
        </template>
      </div>
    </div>

    <!-- 题目解析弹窗（P-B04） -->
    <el-dialog v-model="detailVisible" title="题目解析" width="640px" destroy-on-close>
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <div class="detail-badges">
            <span class="badge badge-type">{{ typeLabel(detail.type) }}</span>
            <span class="badge" :class="`badge-d${detail.difficulty}`">
              {{ difficultyLabel(detail.difficulty) }}
            </span>
            <span v-if="detail.inWrongBook" class="badge badge-wrong">已加入错题本</span>
          </div>
          <div class="detail-content">{{ detail.content }}</div>

          <!-- 选项（正误经 answer 映射） -->
          <div v-if="detail.options.length > 0" class="detail-options">
            <div
              v-for="opt in detail.options"
              :key="opt.key"
              class="detail-option"
              :class="detailOptionClass(opt.key)"
            >
              <span class="detail-option-key">{{ opt.key }}</span>
              <span>{{ opt.text }}</span>
            </div>
          </div>

          <!-- 登录后：正确答案与解析 -->
          <template v-if="detail.answer">
            <div class="detail-answer">
              <strong v-if="detail.type === 4">参考答案：</strong>
              <strong v-else>正确答案：</strong>
              <span :class="{ 'answer-text': detail.type === 3 || detail.type === 4 }">
                {{ detail.answer }}
              </span>
            </div>
            <div class="detail-analysis">
              <strong>解析：</strong>
              <span>{{ detail.analysis || '暂无解析' }}</span>
            </div>
          </template>
          <el-alert
            v-else
            type="info"
            :closable="false"
            show-icon
            title="登录后可查看正确答案与解析"
          />
        </template>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button
          v-if="detail"
          type="primary"
          @click="detailVisible = false; startQuestionPractice(detail.id)"
        >
          开始练习
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  max-width: 1200px;
  margin: 0 auto;
  padding: 32px 16px 48px;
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

/* ---------- 左右分栏 ---------- */
.catalog-layout {
  display: grid;
  grid-template-columns: 240px 1fr;
  gap: 16px;
  align-items: start;
}
.subject-sidebar {
  position: sticky;
  top: 76px;
}
.sidebar-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 16px 12px;
}
.sidebar-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  margin: 0 0 10px;
  padding: 0 8px;
}
.subject-menu {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-height: 120px;
}
.subject-item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 9px 10px;
  border: none;
  background: none;
  border-radius: 8px;
  cursor: pointer;
  font-size: 13px;
  color: var(--text-secondary);
  text-align: left;
  transition: all 0.15s;
}
.subject-item:hover {
  background: var(--bg-hover);
  color: var(--text-primary);
}
.subject-item.active {
  background: rgb(102 126 234 / 10%);
  color: var(--color-primary);
  font-weight: 600;
}
.subject-icon {
  font-size: 17px;
  flex-shrink: 0;
}
.subject-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.subject-count {
  min-width: 20px;
  height: 18px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--bg-hover);
  color: var(--text-secondary);
  font-size: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.subject-item.active .subject-count {
  background: var(--color-primary);
  color: #fff;
}

.catalog-main {
  min-width: 0;
}

/* ---------- 阶段视图 ---------- */
.view-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 20px 24px;
  margin-bottom: 16px;
}
.view-head-left {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}
.view-icon {
  width: 48px;
  height: 48px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  background: var(--bg-section);
  border-radius: 10px;
  flex-shrink: 0;
}
.view-title {
  font-size: 17px;
  font-weight: 600;
  color: var(--text-primary);
}
.view-subtitle {
  font-size: 13px;
  color: var(--text-secondary);
  margin-top: 4px;
  line-height: 1.5;
}
.view-count {
  font-size: 13px;
  color: var(--text-secondary);
  flex-shrink: 0;
}

.stage-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 160px;
}
.stage-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 18px 24px;
  transition: all 0.2s;
}
.stage-item:hover {
  box-shadow: 0 4px 14px rgb(0 0 0 / 6%);
}
.stage-info {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}
.stage-icon {
  width: 44px;
  height: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  background: var(--bg-section);
  border-radius: 10px;
  flex-shrink: 0;
}
.stage-name {
  font-size: 15px;
  font-weight: 500;
  color: var(--text-primary);
}
.stage-count {
  font-size: 13px;
  color: var(--text-secondary);
  margin-top: 4px;
}
.stage-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

/* ---------- 题目视图 ---------- */
.catalog-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}
.catalog-path {
  font-size: 14px;
  color: var(--text-secondary);
}
.catalog-path strong {
  color: var(--text-primary);
  font-weight: 500;
}
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 12px 16px;
  margin-bottom: 16px;
}
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.filter-group {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.filter-btn {
  padding: 6px 14px;
  border: 1px solid var(--border-color);
  border-radius: 999px;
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
.search-box {
  display: flex;
  align-items: center;
  gap: 6px;
  border: 1px solid var(--border-color);
  border-radius: 999px;
  padding: 5px 14px;
  background: var(--bg-primary);
}
.search-box input {
  border: none;
  outline: none;
  background: none;
  font-size: 13px;
  width: 180px;
  color: var(--text-primary);
}
.search-box input::placeholder {
  color: var(--text-secondary);
}

.question-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 200px;
}
.question-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 22px 24px;
  transition: all 0.2s;
}
.question-card:hover {
  box-shadow: 0 6px 18px rgb(0 0 0 / 7%);
  transform: translateY(-2px);
}
.question-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.question-number {
  font-size: 13px;
  color: var(--text-secondary);
  margin-bottom: 8px;
}
.question-content {
  font-size: 16px;
  font-weight: 500;
  color: var(--text-primary);
  line-height: 1.6;
}
.question-badges {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}
.badge {
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
  background: var(--bg-hover);
  color: var(--text-secondary);
  white-space: nowrap;
}
.badge-type {
  background: rgb(102 126 234 / 10%);
  color: var(--color-primary);
}
.badge-d1 {
  background: rgb(103 194 58 / 12%);
  color: #67c23a;
}
.badge-d2 {
  background: rgb(230 162 60 / 12%);
  color: #e6a23c;
}
.badge-d3 {
  background: rgb(245 108 108 / 10%);
  color: #f56c6c;
}
.badge-wrong {
  background: rgb(245 108 108 / 10%);
  color: #f56c6c;
}
.question-meta {
  display: flex;
  align-items: center;
  gap: 20px;
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid var(--border-color);
  font-size: 13px;
  color: var(--text-secondary);
  flex-wrap: wrap;
}
.question-tags {
  display: flex;
  gap: 8px;
  margin-left: auto;
  flex-wrap: wrap;
}
.tag {
  padding: 4px 10px;
  background: var(--bg-section);
  border-radius: 999px;
  font-size: 12px;
  color: var(--text-secondary);
}
.question-actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}

/* ---------- 空态与分页 ---------- */
.empty-state {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 56px 24px;
  text-align: center;
}
.empty-icon {
  font-size: 40px;
  margin-bottom: 12px;
}
.empty-text {
  font-size: 14px;
  color: var(--text-secondary);
}
.pagination-wrapper {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 24px;
  flex-wrap: wrap;
  gap: 12px;
}
.pagination-info {
  font-size: 14px;
  color: var(--text-secondary);
}

/* ---------- 详情弹窗 ---------- */
.detail-body {
  min-height: 120px;
}
.detail-badges {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
}
.detail-content {
  font-size: 15px;
  line-height: 1.7;
  color: var(--text-primary);
  font-weight: 500;
  white-space: pre-wrap;
  margin-bottom: 16px;
}
.detail-options {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 16px;
}
.detail-option {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 14px;
  border: 1.5px solid var(--border-color);
  border-radius: 8px;
  font-size: 14px;
  color: var(--text-primary);
  line-height: 1.6;
}
.detail-option.correct {
  border-color: #67c23a;
  background: rgb(103 194 58 / 8%);
}
.detail-option-key {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--bg-hover);
  color: var(--text-secondary);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
  flex-shrink: 0;
}
.detail-option.correct .detail-option-key {
  background: #67c23a;
  color: #fff;
}
.detail-answer,
.detail-analysis {
  font-size: 14px;
  color: var(--text-primary);
  line-height: 1.7;
  margin-bottom: 10px;
  white-space: pre-wrap;
}
.detail-answer .answer-text {
  background: var(--bg-section);
  border-radius: 8px;
  padding: 8px 12px;
  display: inline-block;
}
.detail-analysis span {
  color: var(--text-secondary);
}

/* ---------- 响应式 ---------- */
@media (max-width: 900px) {
  .catalog-layout {
    grid-template-columns: 1fr;
  }
  .subject-sidebar {
    position: static;
  }
  .subject-menu {
    flex-direction: row;
    flex-wrap: wrap;
  }
  .subject-item {
    width: auto;
  }
  .stage-item {
    flex-direction: column;
    align-items: flex-start;
  }
  .question-header {
    flex-direction: column;
  }
  .question-tags {
    margin-left: 0;
  }
  .search-box input {
    width: 120px;
  }
}
</style>
