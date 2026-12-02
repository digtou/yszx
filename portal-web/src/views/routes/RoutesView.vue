<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  completeRouteCourse,
  getRouteDetail,
  getRoutes,
  type RouteCourseItem,
  type RouteDetail,
  type RouteProgress,
  type RouteSubjectNode,
} from '@/api/modules/route'

/**
 * 学习路线页（04 §4.6 P-R01~P-R03；原型 prototype/portal/routes.html）：
 * 学科卡片网格（一排 5 个，只显路线数量）→ 路线 Tab（多路线智能默认）→
 * 路线头部进度 → 有序课程列表 + 标记已学完（幂等、不可取消）。
 * 三处空态：未选学科 / 学科无启用路线 / 路线无课程（D4-24）。
 */
const nodes = ref<RouteSubjectNode[]>([])
const loading = ref(true)
const activeSubjectId = ref<number | null>(null)
const activeRouteId = ref<number | null>(null)
const detail = ref<RouteDetail | null>(null)
const detailLoading = ref(false)
const markingRouteCourseId = ref<number | null>(null)

/**
 * 封面图加载失败按 URL 记录并回退占位（B 站 CDN 对带 Referer 请求 403，
 * 已用 referrerpolicy="no-referrer" 规避；失效链接兜底 🎬）。
 */
const brokenCovers = reactive(new Set<string>())

/** 当前选中学科节点 */
const activeSubject = computed(
  () => nodes.value.find((n) => n.subjectId === activeSubjectId.value) ?? null,
)

/** 路线头部进度（Tab 与头部两处进度在标记完成后同步刷新，R11③） */
const headerProgress = ref<RouteProgress>({ courseCount: 0, completedCourseCount: 0, progress: 0 })

/** 初始空态：尚未选择学科 */
const showInitialHint = computed(() => activeSubjectId.value === null)

/** 学科空态：该学科无启用路线 */
const showSubjectEmpty = computed(
  () => activeSubject.value !== null && activeSubject.value.routeCount === 0,
)

/** 路线详情区可见 */
const showDetail = computed(() => activeSubject.value !== null && activeRouteId.value !== null)

async function load(): Promise<void> {
  loading.value = true
  try {
    nodes.value = await getRoutes()
    // 刷新后保持既有选择（学科仍存在则维持，否则回到初始空态）
    if (activeSubjectId.value !== null) {
      const still = nodes.value.some((n) => n.subjectId === activeSubjectId.value)
      if (!still) resetSelection()
      else if (activeRouteId.value !== null && !selectDefaultRoute()) resetSelection()
    }
  } finally {
    loading.value = false
  }
}

function resetSelection(): void {
  activeSubjectId.value = null
  activeRouteId.value = null
  detail.value = null
}

/** 智能默认 = routes[0]（后端已按最近学习优先排序）；返回该学科是否有路线 */
function selectDefaultRoute(): boolean {
  const subject = activeSubject.value
  if (!subject || subject.routes.length === 0) {
    activeRouteId.value = null
    detail.value = null
    return false
  }
  activeRouteId.value = subject.routes[0].id
  return true
}

async function loadDetail(routeId: number): Promise<void> {
  detailLoading.value = true
  try {
    detail.value = await getRouteDetail(routeId)
    const brief = activeSubject.value?.routes.find((r) => r.id === routeId)
    headerProgress.value = brief
      ? {
          courseCount: brief.courseCount,
          completedCourseCount: brief.completedCourseCount,
          progress: brief.progress,
        }
      : {
          courseCount: detail.value.courses.length,
          completedCourseCount: detail.value.courses.filter((c) => c.completed).length,
          progress: percentOf(
            detail.value.courses.filter((c) => c.completed).length,
            detail.value.courses.length,
          ),
        }
  } finally {
    detailLoading.value = false
  }
}

/** 选中学科（切换学科回到默认路线；学科无路线进入空态） */
function selectSubject(node: RouteSubjectNode): void {
  const changed = activeSubjectId.value !== node.subjectId
  activeSubjectId.value = node.subjectId
  if (node.routes.length === 0) {
    activeRouteId.value = null
    detail.value = null
    return
  }
  selectDefaultRoute()
  if (activeRouteId.value !== null) {
    void loadDetail(activeRouteId.value)
    if (changed) {
      // 平滑滚动到路线详情区（原型 selectSubject 行为）
      setTimeout(() => {
        document.getElementById('route-detail')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
      }, 50)
    }
  }
}

/** 同一学科内切换路线 Tab */
function selectRoute(routeId: number): void {
  if (activeRouteId.value === routeId) return
  activeRouteId.value = routeId
  void loadDetail(routeId)
}

/** 标记已学完（P-R03 幂等）：刷新课程完成态 + 路线 Tab 与头部两处进度 */
async function markCompleted(course: RouteCourseItem): Promise<void> {
  if (course.completed || markingRouteCourseId.value !== null) return
  markingRouteCourseId.value = course.routeCourseId
  try {
    const progress = await completeRouteCourse(course.routeCourseId, course.courseId)
    course.completed = true
    headerProgress.value = progress
    const subject = activeSubject.value
    const brief = subject?.routes.find((r) => r.id === activeRouteId.value)
    if (brief) {
      brief.courseCount = progress.courseCount
      brief.completedCourseCount = progress.completedCourseCount
      brief.progress = progress.progress
    }
    ElMessage.success('已标记为学完，进度已更新')
  } catch {
    // 错误提示已由请求拦截器统一给出
  } finally {
    markingRouteCourseId.value = null
  }
}

function percentOf(completed: number, total: number): number {
  if (total <= 0) return 0
  return Math.round((completed * 100) / total)
}

/** 分钟 → 「X 小时 Y 分钟」 */
function formatMinutes(minutes: number | null | undefined): string {
  if (!minutes || minutes <= 0) return '0 分钟'
  const h = Math.floor(minutes / 60)
  const m = Math.round(minutes % 60)
  if (h > 0 && m > 0) return `${h} 小时 ${m} 分钟`
  if (h > 0) return `${h} 小时`
  return `${m} 分钟`
}

function courseTotalDuration(): number {
  if (!detail.value) return 0
  return detail.value.courses.reduce((sum, c) => sum + (c.durationMinutes ?? 0), 0)
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="page">
    <!-- 页头 -->
    <div class="page-header">
      <h1 class="page-title">学习路线</h1>
      <p class="page-subtitle">系统化的学习路径，助你成为技术大牛</p>
    </div>

    <div v-loading="loading" class="route-page">
      <!-- 学科选择 -->
      <h2 class="section-title">选择学科方向</h2>
      <p class="section-hint">选择一个学科，查看该学科的学习路线与学习进度</p>

      <div class="subject-grid">
        <div
          v-for="node in nodes"
          :key="node.subjectId"
          class="subject-card fade-in"
          :class="{
            active: node.subjectId === activeSubjectId,
            'no-route': node.routeCount === 0,
          }"
          @click="selectSubject(node)"
        >
          <span class="subject-icon">{{ node.subjectIcon }}</span>
          <div class="subject-name">{{ node.subjectName }}</div>
          <div class="subject-route-count">
            {{ node.routeCount > 0 ? `${node.routeCount} 条路线` : '暂未开放' }}
          </div>
        </div>
      </div>

      <!-- 初始空态 -->
      <div v-if="showInitialHint" class="empty-hint">
        👆 请选择一个学科方向，查看对应的系统化学习路线
      </div>

      <!-- 学科无启用路线空态 -->
      <div v-else-if="showSubjectEmpty" class="empty-hint">
        😅 该学科暂无学习路线，敬请期待
      </div>

      <!-- 路线详情区 -->
      <div v-show="showDetail" id="route-detail" class="route-detail">
        <!-- 路线切换（一个学科有多条路线时展示） -->
        <div v-if="(activeSubject?.routes.length ?? 0) > 1" class="route-tabs">
          <span class="route-tabs-label">本学科共 {{ activeSubject?.routes.length }} 条路线：</span>
          <div
            v-for="route in activeSubject?.routes"
            :key="route.id"
            class="route-tab"
            :class="{ active: route.id === activeRouteId }"
            @click="selectRoute(route.id)"
          >
            <span>{{ route.name }}</span>
            <span class="route-tab-progress">
              {{ route.completedCourseCount }}/{{ route.courseCount }}
            </span>
          </div>
        </div>

        <!-- 路线头部（含进度） -->
        <div v-loading="detailLoading" class="route-header-card">
          <template v-if="detail">
            <div class="route-title-row">
              <span class="route-subject-icon">{{ activeSubject?.subjectIcon }}</span>
              <span class="route-name">{{ detail.name }}</span>
              <span v-if="detail.targetEducation" class="route-badge">
                🎓 {{ detail.targetEducation }}
              </span>
            </div>
            <p v-if="detail.description" class="route-desc">{{ detail.description }}</p>
            <div class="route-stats">
              <span class="route-stat-item">
                📚 共 <span class="stat-val">{{ detail.courses.length }}</span> 门课程
              </span>
              <span class="route-stat-item">
                ⏱ 总计 <span class="stat-val">{{ formatMinutes(courseTotalDuration()) }}</span>
              </span>
              <span class="route-stat-item">🎯 <span class="stat-val">按列表顺序学习</span></span>
            </div>
            <div class="route-progress-row">
              <div class="progress-bar">
                <div
                  class="progress-bar-inner"
                  :style="{ width: `${headerProgress.progress}%` }"
                />
              </div>
              <span class="route-progress-text">
                已完成
                <span class="stat-val">
                  {{ headerProgress.completedCourseCount }}/{{ headerProgress.courseCount }}
                </span>
                门 · {{ headerProgress.progress }}%
              </span>
            </div>
          </template>
        </div>

        <!-- 路线课程列表（列表顺序即学习顺序） -->
        <div v-loading="detailLoading" class="route-courses-card">
          <div class="route-courses-header">
            <div class="route-courses-title">📚 路线课程</div>
            <div class="route-courses-tip">
              共 {{ detail?.courses.length ?? 0 }} 门课程，按顺序学习效果更佳
            </div>
          </div>

          <div v-if="detail && detail.courses.length > 0" class="courses-list">
            <div
              v-for="(course, idx) in detail.courses"
              :key="course.routeCourseId"
              class="course-item"
              :class="{ completed: course.completed }"
            >
              <div class="course-order">{{ idx + 1 }}</div>
              <div class="course-thumb">
                <img
                  v-if="course.coverUrl && !brokenCovers.has(course.coverUrl)"
                  :src="course.coverUrl"
                  alt=""
                  referrerpolicy="no-referrer"
                  @error="brokenCovers.add(course.coverUrl!)"
                />
                <div v-else class="thumb-placeholder">🎬</div>
              </div>
              <div class="course-info">
                <div class="course-title">{{ course.name }}</div>
                <div class="course-meta">
                  <span v-if="course.bvid" class="bvid-badge">{{ course.bvid }}</span>
                  <span>⏱ {{ formatMinutes(course.durationMinutes) }}</span>
                </div>
              </div>
              <div class="course-actions">
                <a
                  v-if="course.bvid"
                  class="btn-bilibili"
                  :href="`https://www.bilibili.com/video/${course.bvid}`"
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  ▶ 去B站学习
                </a>
                <button
                  v-if="!course.completed"
                  class="btn-complete"
                  type="button"
                  :disabled="markingRouteCourseId === course.routeCourseId"
                  @click="markCompleted(course)"
                >
                  {{
                    markingRouteCourseId === course.routeCourseId ? '标记中...' : '标记已学完'
                  }}
                </button>
                <button v-else class="btn-complete done" type="button" disabled>
                  ✓ 已学完
                </button>
              </div>
            </div>
          </div>
          <div v-else class="courses-empty">📺 课程筹备中，敬请期待</div>
        </div>
      </div>
    </div>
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

.section-title {
  font-size: 18px;
  font-weight: 700;
  color: var(--text-primary);
  margin: 0 0 6px;
}
.section-hint {
  font-size: 13px;
  color: var(--text-secondary);
  margin: 0 0 20px;
}

/* ---------- 学科网格：一排 5 个，窄屏 4/3/2 回落 ---------- */
.subject-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 16px;
  margin-bottom: 32px;
}
.subject-card {
  background: var(--bg-primary);
  border: 2px solid var(--border-color);
  border-radius: 12px;
  padding: 20px 16px;
  cursor: pointer;
  transition: all 0.2s;
  text-align: center;
}
.subject-card:hover {
  border-color: var(--color-primary);
  box-shadow: 0 4px 12px rgb(0 0 0 / 6%);
  transform: translateY(-2px);
}
.subject-card.active {
  border-color: var(--color-primary);
  background: rgb(102 126 234 / 4%);
  box-shadow: 0 0 0 3px rgb(102 126 234 / 15%);
}
.subject-card.no-route {
  opacity: 0.68;
  background: var(--bg-section);
}
.subject-icon {
  font-size: 36px;
  display: block;
  margin-bottom: 8px;
}
.subject-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 4px;
}
.subject-route-count {
  font-size: 12px;
  color: var(--text-secondary);
}

/* ---------- 空态 ---------- */
.empty-hint {
  padding: 20px;
  text-align: center;
  font-size: 14px;
  color: var(--text-secondary);
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
}

/* ---------- 路线 Tab ---------- */
.route-tabs {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}
.route-tabs-label {
  font-size: 13px;
  color: var(--text-secondary);
}
.route-tab {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 16px;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary);
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.2s;
}
.route-tab:hover {
  color: var(--color-primary);
  border-color: var(--color-primary);
}
.route-tab.active {
  color: #fff;
  background: var(--color-primary);
  border-color: var(--color-primary);
}
.route-tab-progress {
  padding: 1px 8px;
  font-size: 11px;
  border-radius: 999px;
  background: rgb(102 126 234 / 12%);
  color: var(--color-primary);
}
.route-tab.active .route-tab-progress {
  background: rgb(255 255 255 / 25%);
  color: #fff;
}

/* ---------- 路线头部 ---------- */
.route-header-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  box-shadow: 0 2px 8px rgb(0 0 0 / 4%);
  padding: 28px 32px;
  margin-bottom: 28px;
}
.route-title-row {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.route-subject-icon {
  font-size: 28px;
}
.route-name {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
}
.route-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 12px;
  font-size: 13px;
  font-weight: 500;
  background: rgb(102 126 234 / 10%);
  color: var(--color-primary);
  border-radius: 999px;
  white-space: nowrap;
}
.route-desc {
  font-size: 14px;
  color: var(--text-secondary);
  line-height: 1.6;
  margin: 0 0 16px;
}
.route-stats {
  display: flex;
  gap: 24px;
  flex-wrap: wrap;
}
.route-stat-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--text-secondary);
}
.stat-val {
  font-weight: 600;
  color: var(--text-primary);
}
.route-progress-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px solid var(--border-color);
}
.progress-bar {
  flex: 1;
  max-width: 420px;
  height: 8px;
  background: #eef1f5;
  border-radius: 999px;
  overflow: hidden;
}
.progress-bar-inner {
  height: 100%;
  background: linear-gradient(135deg, var(--color-primary), #8fa3f5);
  border-radius: inherit;
  transition: width 0.3s ease;
}
.route-progress-text {
  font-size: 13px;
  color: var(--text-secondary);
  white-space: nowrap;
}
.route-progress-text .stat-val {
  color: var(--color-primary);
}

/* ---------- 路线课程 ---------- */
.route-courses-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  box-shadow: 0 2px 8px rgb(0 0 0 / 4%);
  padding: 20px 24px;
}
.route-courses-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 4px;
}
.route-courses-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}
.route-courses-tip {
  font-size: 12px;
  color: var(--text-secondary);
}
.courses-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--border-color);
}
.course-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  background: var(--bg-section);
  border-radius: 8px;
  transition: all 0.2s;
}
.course-item:hover {
  background: rgb(102 126 234 / 5%);
}
.course-item.completed {
  background: rgb(103 194 58 / 7%);
}
.course-order {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: rgb(102 126 234 / 10%);
  color: var(--color-primary);
  font-size: 12px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.course-item.completed .course-order {
  background: rgb(103 194 58 / 15%);
  color: #67c23a;
}
.course-thumb {
  width: 120px;
  height: 68px;
  border-radius: 6px;
  background-color: #e8ecf1;
  flex-shrink: 0;
  overflow: hidden;
}
.course-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.thumb-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  color: #c0c4cc;
}
.course-info {
  flex: 1;
  min-width: 0;
}
.course-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 6px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  line-height: 1.4;
}
.course-item.completed .course-title {
  color: var(--text-secondary);
}
.course-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: var(--text-secondary);
  flex-wrap: wrap;
}
.bvid-badge {
  display: inline-block;
  padding: 2px 8px;
  background: rgb(230 162 60 / 10%);
  color: #e6a23c;
  border-radius: 4px;
  font-size: 11px;
  font-family: monospace;
}
.course-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}
.btn-bilibili {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 14px;
  font-size: 12px;
  font-weight: 500;
  background: linear-gradient(135deg, #fb7299, #f5728b);
  color: #fff;
  border: none;
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.2s;
  white-space: nowrap;
  text-decoration: none;
}
.btn-bilibili:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgb(251 114 153 / 40%);
}
.btn-complete {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 14px;
  font-size: 12px;
  font-weight: 500;
  background: var(--bg-primary);
  color: var(--color-primary);
  border: 1px solid var(--color-primary);
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.2s;
  white-space: nowrap;
}
.btn-complete:hover:not(:disabled) {
  background: rgb(102 126 234 / 8%);
}
.btn-complete:disabled {
  cursor: not-allowed;
  opacity: 0.7;
}
.btn-complete.done {
  background: #f4f6f9;
  color: #67c23a;
  border-color: #d9e6c8;
  cursor: default;
}
.courses-empty {
  padding: 16px;
  text-align: center;
  font-size: 14px;
  color: var(--text-secondary);
  background: var(--bg-section);
  border-radius: 8px;
  margin-top: 12px;
}

/* ---------- 动画与响应式 ---------- */
.fade-in {
  animation: fadeInUp 0.4s ease both;
}
@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translateY(20px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 1200px) {
  .subject-grid {
    grid-template-columns: repeat(4, 1fr);
  }
}
@media (max-width: 1024px) {
  .subject-grid {
    grid-template-columns: repeat(3, 1fr);
  }
}
@media (max-width: 768px) {
  .subject-grid {
    grid-template-columns: repeat(2, 1fr);
    gap: 12px;
  }
  .route-header-card {
    padding: 20px;
  }
  .route-progress-row {
    flex-wrap: wrap;
  }
  .course-item {
    flex-wrap: wrap;
  }
  .course-thumb {
    width: 80px;
    height: 46px;
  }
  .course-actions {
    width: 100%;
    justify-content: flex-end;
  }
}
</style>
