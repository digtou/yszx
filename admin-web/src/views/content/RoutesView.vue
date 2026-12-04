<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  addRouteCourses,
  createRoute,
  deleteRoute,
  formatDuration,
  getRouteCandidates,
  getRouteDetail,
  getRoutes,
  getRouteSubjectOptions,
  removeRouteCourse,
  sortRouteCourses,
  updateRoute,
  updateRouteStatus,
  type CandidateGroup,
  type RouteCard,
  type RouteDetail,
  type RouteSaveRequest,
  type SubjectOption,
} from '@/api/modules/routes'

/**
 * 学习路线（需求 §4.3.5 / 04 §5.7 A-R01~A-R11）：
 * 卡片网格（全量不分页）+ 新建/编辑（基本信息）+ 路线详情课程管理（添加/移除/↑↓ 排序）+
 * 从课程库添加（分组多选，已添加置灰）+ 学员视角预览。
 * 路线允许重名；删除级联逻辑删除路线课程；启停仅影响学员端可见性。
 */
const loading = ref(false)
const routes = ref<RouteCard[]>([])
const subjectOptions = ref<SubjectOption[]>([])

async function loadAll(): Promise<void> {
  loading.value = true
  try {
    routes.value = await getRoutes()
  } finally {
    loading.value = false
  }
}

/** 路线图标：空值用学科图标兜底（04 A-R01） */
function routeIcon(route: RouteCard): string {
  return route.icon || route.subjectIcon || '🗺️'
}

// ---------- 新建 / 编辑（基本信息） ----------
const dialogVisible = ref(false)
const dialogSaving = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  name: '',
  subjectId: undefined as number | undefined,
  icon: '',
  targetEducation: '',
  description: '',
  status: 1,
})

const rules: FormRules = {
  name: [
    { required: true, message: '请输入路线名称', trigger: 'blur' },
    { max: 100, message: '路线名称长度不能超过 100', trigger: 'blur' },
  ],
  subjectId: [{ required: true, message: '请选择关联学科', trigger: 'change' }],
  icon: [{ max: 50, message: '路线图标长度不能超过 50', trigger: 'blur' }],
  targetEducation: [{ max: 100, message: '适合学历长度不能超过 100', trigger: 'blur' }],
  description: [{ max: 1000, message: '路线描述长度不能超过 1000', trigger: 'blur' }],
}

function openCreate(): void {
  editingId.value = null
  form.name = ''
  form.subjectId = subjectOptions.value[0]?.id
  form.icon = ''
  form.targetEducation = ''
  form.description = ''
  form.status = 1
  dialogVisible.value = true
}

function openEdit(route: RouteCard): void {
  editingId.value = route.id
  form.name = route.name
  form.subjectId = route.subjectId
  form.icon = route.icon ?? ''
  form.targetEducation = route.targetEducation ?? ''
  form.description = route.description ?? ''
  form.status = route.status
  dialogVisible.value = true
}

async function submitForm(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  const payload: RouteSaveRequest = {
    name: form.name.trim(),
    subjectId: form.subjectId!,
    targetEducation: form.targetEducation.trim() || null,
    icon: form.icon.trim() || null,
    description: form.description.trim() || null,
    status: form.status,
  }
  dialogSaving.value = true
  try {
    if (editingId.value === null) {
      // A-R02 → 取得路线 id 后进入课程管理（04 A-R02 调用顺序：基本信息 → 追加课程）
      const { id } = await createRoute(payload)
      ElMessage.success('路线创建成功，请添加课程')
      dialogVisible.value = false
      await loadAll()
      await openDetail(id, true)
    } else {
      await updateRoute(editingId.value, payload)
      ElMessage.success('路线修改成功')
      dialogVisible.value = false
      await loadAll()
    }
  } finally {
    dialogSaving.value = false
  }
}

// ---------- 状态切换 / 删除 ----------
async function toggleStatus(route: RouteCard): Promise<void> {
  const enable = route.status !== 1
  await updateRouteStatus(route.id, enable ? 1 : 0)
  ElMessage.success(enable ? '路线已启用' : '路线已禁用')
  await loadAll()
}

async function handleDelete(route: RouteCard): Promise<void> {
  await ElMessageBox.confirm(
    `删除后路线及路线课程关联将不可见（学员完成记录保留），确定要删除路线「${route.name}」吗？`,
    '提示',
    { confirmButtonText: '删除', cancelButtonText: '取消', type: 'error' },
  )
  await deleteRoute(route.id)
  ElMessage.success('删除成功')
  await loadAll()
}

// ---------- 路线详情（课程管理） ----------
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<RouteDetail | null>(null)

async function openDetail(id: number, autoOpenPicker = false): Promise<void> {
  detailVisible.value = true
  detailLoading.value = true
  try {
    detail.value = await getRouteDetail(id)
  } finally {
    detailLoading.value = false
  }
  if (autoOpenPicker) {
    openPicker()
  }
}

async function reloadDetail(): Promise<void> {
  if (!detail.value) return
  detail.value = await getRouteDetail(detail.value.id)
  await loadAll()
}

async function handleRemoveCourse(courseId: number, courseName: string): Promise<void> {
  if (!detail.value) return
  await ElMessageBox.confirm(`确定要将「${courseName}」从本路线移除吗？`, '提示', {
    confirmButtonText: '移除',
    cancelButtonText: '取消',
    type: 'warning',
  })
  await removeRouteCourse(detail.value.id, courseId)
  ElMessage.success('课程已移除')
  await reloadDetail()
}

async function moveCourse(index: number, direction: -1 | 1): Promise<void> {
  if (!detail.value) return
  const courses = detail.value.courses
  const target = index + direction
  if (target < 0 || target >= courses.length) return
  const ids = courses.map((c) => c.courseId)
  const tmp = ids[index]
  ids[index] = ids[target]
  ids[target] = tmp
  await sortRouteCourses(detail.value.id, ids)
  await reloadDetail()
}

// ---------- 从课程库添加（分组多选） ----------
const pickerVisible = ref(false)
const pickerLoading = ref(false)
const pickerKeyword = ref('')
const pickerGroups = ref<CandidateGroup[]>([])
/** 待添加课程（按加入顺序 = 添加后的学习顺序） */
const pendingCourses = ref<Array<{ courseId: number; name: string; bvid: string | null; durationMinutes: number }>>([])

function openPicker(): void {
  pickerKeyword.value = ''
  pendingCourses.value = []
  pickerVisible.value = true
  loadCandidates()
}

async function loadCandidates(): Promise<void> {
  if (!detail.value) return
  pickerLoading.value = true
  try {
    const data = await getRouteCandidates(detail.value.id, pickerKeyword.value.trim() || undefined)
    pickerGroups.value = data.groups
  } finally {
    pickerLoading.value = false
  }
}

function isPending(courseId: number): boolean {
  return pendingCourses.value.some((p) => p.courseId === courseId)
}

function togglePick(courseId: number, name: string, bvid: string | null, durationMinutes: number, added: boolean): void {
  if (added) return
  const index = pendingCourses.value.findIndex((p) => p.courseId === courseId)
  if (index >= 0) {
    pendingCourses.value.splice(index, 1)
  } else {
    pendingCourses.value.push({ courseId, name, bvid, durationMinutes })
  }
}

function movePending(index: number, direction: -1 | 1): void {
  const target = index + direction
  if (target < 0 || target >= pendingCourses.value.length) return
  const tmp = pendingCourses.value[index]
  pendingCourses.value[index] = pendingCourses.value[target]
  pendingCourses.value[target] = tmp
}

function removePending(index: number): void {
  pendingCourses.value.splice(index, 1)
}

async function submitPicker(): Promise<void> {
  if (!detail.value) return
  if (!pendingCourses.value.length) {
    ElMessage.warning('请先选择要添加的课程')
    return
  }
  pickerLoading.value = true
  try {
    const result = await addRouteCourses(
      detail.value.id,
      pendingCourses.value.map((p) => p.courseId),
    )
    ElMessage.success(
      result.skippedCount > 0
        ? `添加完成：新增 ${result.addedCount} 门、跳过已添加 ${result.skippedCount} 门`
        : `已添加 ${result.addedCount} 门课程`,
    )
    pickerVisible.value = false
    await reloadDetail()
  } finally {
    pickerLoading.value = false
  }
}

// ---------- 学员视角预览 ----------
const previewVisible = ref(false)
const previewRoute = ref<RouteCard | null>(null)
const previewCourses = ref<RouteDetail['courses']>([])

async function openPreview(route: RouteCard): Promise<void> {
  previewRoute.value = route
  previewCourses.value = []
  previewVisible.value = true
  const data = await getRouteDetail(route.id)
  previewCourses.value = data.courses
}

const previewTotal = computed(() => {
  const minutes = previewCourses.value.reduce((sum, c) => sum + c.durationMinutes, 0)
  return formatDuration(minutes)
})

onMounted(async () => {
  subjectOptions.value = await getRouteSubjectOptions()
  await loadAll()
  // 数据看板「创建新路线」快捷入口：进入本页自动打开新建弹窗（需求 §4.2）
  if (sessionStorage.getItem('adminRouteAction') === 'create') {
    sessionStorage.removeItem('adminRouteAction')
    openCreate()
  }
})
</script>

<template>
  <div class="page">
    <!-- 页头 -->
    <el-card shadow="never" class="header-card">
      <div class="header-bar">
        <div>
          <div class="page-title">学习路线</div>
          <div class="page-sub">共 {{ routes.length }} 条路线 · 课程顺序即学习顺序，路线允许重名</div>
        </div>
        <el-button v-permission="'route:add'" type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>新建路线
        </el-button>
      </div>
    </el-card>

    <!-- 路线卡片网格 -->
    <div v-loading="loading" class="route-grid">
      <el-empty
        v-if="!loading && !routes.length"
        description="暂无学习路线，点击上方新建路线创建一条"
      />
      <el-card v-for="route in routes" :key="route.id" shadow="hover" class="route-card">
        <div class="route-head">
          <div class="route-title">
            <span class="route-icon">{{ routeIcon(route) }}</span>
            <div>
              <div class="route-name">{{ route.name }}</div>
              <div class="route-tags">
                <el-tag size="small" effect="plain">{{ route.subjectName }}</el-tag>
                <el-tag v-if="route.targetEducation" size="small" type="info" effect="plain">
                  🎓 {{ route.targetEducation }}
                </el-tag>
              </div>
            </div>
          </div>
          <el-tag :type="route.status === 1 ? 'success' : 'info'" size="small" effect="light">
            {{ route.statusLabel }}
          </el-tag>
        </div>

        <div class="route-stats">
          <div class="route-stat">
            <div class="stat-num">{{ route.courseCount }}</div>
            <div class="stat-cap">门课程</div>
          </div>
          <div class="route-stat">
            <div class="stat-num">{{ formatDuration(route.totalDurationMinutes) }}</div>
            <div class="stat-cap">总时长</div>
          </div>
          <div class="route-stat">
            <el-switch
              v-permission="'route:edit'"
              :model-value="route.status === 1"
              size="small"
              active-text="启用"
              inactive-text="禁用"
              inline-prompt
              @change="toggleStatus(route)"
            />
            <div class="stat-cap">状态</div>
          </div>
        </div>

        <div class="route-desc">{{ route.description || '暂无描述' }}</div>

        <div class="course-preview-title">课程预览</div>
        <div v-if="route.coursePreview.length" class="course-preview">
          <div v-for="(item, index) in route.coursePreview" :key="item.courseId" class="preview-item">
            <span class="preview-order">{{ index + 1 }}</span>
            <span class="preview-name">{{ item.name }}</span>
            <span class="preview-duration">{{ formatDuration(item.durationMinutes) }}</span>
          </div>
          <div v-if="route.courseCount > route.coursePreview.length" class="preview-more">
            … 共 {{ route.courseCount }} 门课程，点击查看完整顺序
          </div>
        </div>
        <div v-else class="course-preview-empty">暂无课程</div>

        <div class="route-actions">
          <el-button link type="primary" @click="openPreview(route)"><el-icon><View /></el-icon>预览</el-button>
          <el-button v-permission="'route:view'" link type="success" @click="openDetail(route.id)">
            <el-icon><Notebook /></el-icon>课程管理
          </el-button>
          <el-button v-permission="'route:edit'" link type="warning" @click="openEdit(route)">
            <el-icon><EditPen /></el-icon>编辑
          </el-button>
          <el-button v-permission="'route:delete'" link type="danger" @click="handleDelete(route)">
            <el-icon><Delete /></el-icon>删除
          </el-button>
        </div>
      </el-card>
    </div>

    <!-- 新建 / 编辑路线弹窗（基本信息；课程经「从课程库添加」追加，04 A-R02） -->
    <el-dialog
      v-model="dialogVisible"
      :title="editingId === null ? '新建路线' : '编辑路线'"
      width="560px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="路线名称" prop="name">
          <el-input v-model="form.name" placeholder="例如：Java全栈开发工程师" maxlength="100" />
        </el-form-item>
        <el-form-item label="关联学科" prop="subjectId">
          <el-select v-model="form.subjectId" placeholder="请选择关联学科" style="width: 100%">
            <el-option v-for="subject in subjectOptions" :key="subject.id" :label="subject.name" :value="subject.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">禁用</el-radio>
          </el-radio-group>
          <div class="form-tip">仅影响学员端可见性，0 门课程也可启用</div>
        </el-form-item>
        <el-form-item label="路线图标" prop="icon">
          <el-input v-model="form.icon" placeholder="留空自动使用学科图标" maxlength="50" />
        </el-form-item>
        <el-form-item label="适合学历" prop="targetEducation">
          <el-input
            v-model="form.targetEducation"
            type="textarea"
            :rows="2"
            placeholder="例如：大专及以上学历，具备编程基础更佳"
            maxlength="100"
          />
        </el-form-item>
        <el-form-item label="路线描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            placeholder="请输入路线描述"
            maxlength="1000"
            show-word-limit
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button type="primary" :loading="dialogSaving" @click="submitForm">
          <el-icon><Check /></el-icon>{{ editingId === null ? '创建路线' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 路线详情（课程管理） -->
    <el-drawer v-model="detailVisible" :title="`${detail?.name ?? ''} - 课程管理`" size="720px">
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <!-- 详情卡 -->
          <div class="detail-summary">
            <div class="detail-icon">{{ routeIcon(detail) }}</div>
            <div class="detail-meta">
              <div class="detail-name">
                {{ detail.name }}
                <el-tag :type="detail.status === 1 ? 'success' : 'info'" size="small" effect="light">
                  {{ detail.statusLabel }}
                </el-tag>
              </div>
              <div class="detail-tags">
                <el-tag size="small" effect="plain">{{ detail.subjectName }}</el-tag>
                <el-tag v-if="detail.targetEducation" size="small" type="info" effect="plain">
                  🎓 {{ detail.targetEducation }}
                </el-tag>
              </div>
              <div class="detail-desc">{{ detail.description || '暂无描述' }}</div>
              <div class="detail-stats">
                <span>📚 课程数 <b>{{ detail.courseCount }}</b></span>
                <span>⏱️ 总时长 <b>{{ formatDuration(detail.totalDurationMinutes) }}</b></span>
              </div>
            </div>
          </div>

          <!-- 课程表格 -->
          <div class="detail-toolbar">
            <span class="toolbar-title">路线课程</span>
            <el-button v-permission="'route:edit'" type="primary" size="small" @click="openPicker">
              <el-icon><Plus /></el-icon>从课程库添加
            </el-button>
          </div>

          <el-empty
            v-if="!detail.courses.length"
            description="暂无课程，点击右上角从课程库添加"
            :image-size="80"
          />
          <el-table v-else :data="detail.courses" size="small">
            <el-table-column type="index" label="序号" width="60" align="center" />
            <el-table-column label="BV号" width="130">
              <template #default="{ row }">
                <span class="bvid-text">{{ row.bvid || '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="name" label="课程名称" min-width="200" />
            <el-table-column label="时长" width="90">
              <template #default="{ row }">{{ formatDuration(row.durationMinutes) }}</template>
            </el-table-column>
            <el-table-column prop="sortOrder" label="排序" width="70" align="center" />
            <el-table-column label="操作" width="170" fixed="right">
              <template #default="{ row, $index }">
                <el-button
                  v-permission="'route:edit'"
                  class="sm-btn"
                  title="上移"
                  :disabled="$index === 0"
                  @click="moveCourse($index, -1)"
                >
                  <el-icon><Top /></el-icon>
                </el-button>
                <el-button
                  v-permission="'route:edit'"
                  class="sm-btn"
                  title="下移"
                  :disabled="$index === detail.courses.length - 1"
                  @click="moveCourse($index, 1)"
                >
                  <el-icon><Bottom /></el-icon>
                </el-button>
                <el-button
                  v-permission="'route:edit'"
                  link
                  type="danger"
                  size="small"
                  @click="handleRemoveCourse(row.courseId, row.name)"
                >
                  <el-icon><Delete /></el-icon>移除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-drawer>

    <!-- 从课程库添加（分组多选 + 顺序选择） -->
    <el-dialog v-model="pickerVisible" title="从课程库添加课程" width="720px" destroy-on-close>
      <div v-loading="pickerLoading" class="picker-body">
        <el-input
          v-model="pickerKeyword"
          placeholder="输入课程名称筛选..."
          clearable
          class="picker-search"
          @input="loadCandidates"
          @clear="loadCandidates"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>

        <div class="picker-hint">
          💡 未添加课程点击即可选入右侧顺序表，新添加的课程排在路线末尾，可在顺序表中用 ↑↓ 调整
        </div>

        <div class="picker-groups">
          <div v-for="group in pickerGroups" :key="group.subjectId ?? 'fallback'" class="picker-group">
            <div class="group-title">
              {{ group.mainSubject ? `${group.subjectName} 本学科课程` : `📌 ${group.subjectName}（跨学科补充）` }}
              <span class="group-count">{{ group.courses.length }}</span>
            </div>
            <div v-if="group.courses.length" class="group-courses">
              <div
                v-for="course in group.courses"
                :key="course.courseId"
                class="course-option"
                :class="{ added: course.added, picked: isPending(course.courseId) }"
                @click="togglePick(course.courseId, course.name, course.bvid, course.durationMinutes, course.added)"
              >
                <el-checkbox
                  :model-value="isPending(course.courseId)"
                  :disabled="course.added"
                  @click.stop
                  @change="togglePick(course.courseId, course.name, course.bvid, course.durationMinutes, course.added)"
                />
                <span class="option-bvid">{{ course.bvid || '—' }}</span>
                <span class="option-name">{{ course.name }}</span>
                <span class="option-duration">{{ formatDuration(course.durationMinutes) }}</span>
                <el-tag v-if="course.added" size="small" type="info" effect="plain">已添加</el-tag>
              </div>
            </div>
            <div v-else class="group-empty">该分组暂无匹配课程</div>
          </div>
        </div>

        <!-- 已选顺序表 -->
        <div class="pending-box">
          <div class="pending-title">📋 待添加课程（{{ pendingCourses.length }} 门，按此顺序排在路线末尾）</div>
          <div v-if="pendingCourses.length" class="pending-list">
            <div v-for="(item, index) in pendingCourses" :key="item.courseId" class="pending-item">
              <span class="pending-order">{{ index + 1 }}</span>
              <span class="pending-name">{{ item.name }}</span>
              <span class="pending-duration">{{ formatDuration(item.durationMinutes) }}</span>
              <div class="pending-actions">
                <el-button class="sm-btn" title="上移" :disabled="index === 0" @click="movePending(index, -1)">
                  <el-icon><Top /></el-icon>
                </el-button>
                <el-button class="sm-btn" title="下移" :disabled="index === pendingCourses.length - 1" @click="movePending(index, 1)">
                  <el-icon><Bottom /></el-icon>
                </el-button>
                <el-button class="sm-btn danger" title="移除" @click="removePending(index)">
                  <el-icon><Close /></el-icon>
                </el-button>
              </div>
            </div>
          </div>
          <div v-else class="pending-empty">还没有选择课程</div>
        </div>
      </div>
      <template #footer>
        <el-button @click="pickerVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button
          v-permission="'route:edit'"
          type="primary"
          :loading="pickerLoading"
          :disabled="!pendingCourses.length"
          @click="submitPicker"
        >
          <el-icon><Check /></el-icon>添加 {{ pendingCourses.length }} 门课程
        </el-button>
      </template>
    </el-dialog>

    <!-- 学员视角预览 -->
    <el-dialog v-model="previewVisible" title="学员视角预览" width="640px">
      <div v-if="previewRoute" class="preview-body">
        <div class="preview-head">
          <span class="preview-icon">{{ routeIcon(previewRoute) }}</span>
          <div>
            <div class="preview-title">{{ previewRoute.name }}</div>
            <div class="preview-meta">
              <el-tag size="small" effect="plain">{{ previewRoute.subjectName }}</el-tag>
              <el-tag v-if="previewRoute.targetEducation" size="small" type="info" effect="plain">
                🎓 {{ previewRoute.targetEducation }}
              </el-tag>
              <el-tag :type="previewRoute.status === 1 ? 'success' : 'info'" size="small" effect="light">
                {{ previewRoute.statusLabel }}
              </el-tag>
            </div>
          </div>
        </div>
        <div class="preview-desc">{{ previewRoute.description || '暂无描述' }}</div>
        <div class="preview-stats">
          <span>📚 {{ previewCourses.length }} 门课程</span>
          <span>⏱️ 总时长 {{ previewTotal }}</span>
        </div>
        <div class="preview-list-title">学习顺序</div>
        <div v-if="previewCourses.length" class="preview-list">
          <div v-for="(item, index) in previewCourses" :key="item.courseId" class="preview-row">
            <span class="preview-order">{{ index + 1 }}</span>
            <span class="preview-name">{{ item.name }}</span>
            <span class="preview-duration">{{ formatDuration(item.durationMinutes) }}</span>
          </div>
        </div>
        <el-empty v-else description="暂无课程" :image-size="70" />
      </div>
      <template #footer>
        <el-button type="primary" @click="previewVisible = false"><el-icon><Close /></el-icon>关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.header-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.page-title {
  font-size: 18px;
  font-weight: 600;
}
.page-sub {
  font-size: 13px;
  color: var(--text-secondary);
  margin-top: 4px;
}

/* ---------- 卡片网格（优化版：数据条 + 等高 + 底部操作栏） ---------- */
.route-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(360px, 1fr));
  gap: 16px;
  min-height: 200px;
  align-items: stretch;
}
.route-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  border-radius: 10px;
  transition: box-shadow 0.2s ease, transform 0.2s ease;
}
.route-card:hover {
  transform: translateY(-2px);
}
.route-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
}
.route-title {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  min-width: 0;
}
.route-icon {
  width: 44px;
  height: 44px;
  border-radius: 10px;
  background: linear-gradient(135deg, #eef5ff, #e3edff);
  border: 1px solid #dce8fb;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  flex-shrink: 0;
}
.route-name {
  font-size: 16px;
  font-weight: 600;
  line-height: 1.4;
  color: #303133;
}
.route-tags {
  display: flex;
  gap: 6px;
  margin-top: 6px;
  flex-wrap: wrap;
}

/* 数据条：三等分 + 分隔线 */
.route-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  background: #f7f9fc;
  border: 1px solid var(--border-color);
  border-radius: 8px;
  overflow: hidden;
}
.route-stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  padding: 10px 6px;
  border-left: 1px solid var(--border-color);
}
.route-stat:first-child {
  border-left: none;
}
.stat-num {
  font-size: 17px;
  font-weight: 700;
  color: #303133;
  font-variant-numeric: tabular-nums;
  line-height: 1.2;
}
.stat-cap {
  font-size: 12px;
  color: #909399;
}
.route-desc {
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.65;
  min-height: 42px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.course-preview-title {
  font-size: 12px;
  font-weight: 600;
  color: #909399;
  letter-spacing: 0.04em;
  border-top: 1px dashed var(--border-color);
  padding-top: 10px;
}
.course-preview {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.preview-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12.5px;
  padding: 6px 8px;
  border-radius: 6px;
  transition: background 0.15s ease;
}
.preview-item:hover {
  background: #f5f7fa;
}
.preview-order {
  width: 20px;
  height: 20px;
  border-radius: 6px;
  background: var(--color-primary);
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 600;
  flex-shrink: 0;
}
.preview-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-primary);
}
.preview-duration {
  color: #909399;
  flex-shrink: 0;
  font-variant-numeric: tabular-nums;
}
.preview-more {
  font-size: 12px;
  color: var(--color-primary);
  padding: 4px 8px 0;
}
.course-preview-empty {
  font-size: 12px;
  color: var(--text-secondary);
  padding: 6px 0;
}
.route-actions {
  margin-top: auto;
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  border-top: 1px solid var(--border-color);
  padding-top: 10px;
}
.form-tip {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.6;
}

/* ---------- 详情抽屉 ---------- */
.detail-body {
  min-height: 200px;
}
.detail-summary {
  display: flex;
  gap: 14px;
  background: var(--bg-hover);
  border-radius: 10px;
  padding: 14px;
  margin-bottom: 16px;
}
.detail-icon {
  width: 52px;
  height: 52px;
  border-radius: 12px;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  flex-shrink: 0;
}
.detail-name {
  font-size: 17px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 8px;
}
.detail-tags {
  display: flex;
  gap: 6px;
  margin: 6px 0;
  flex-wrap: wrap;
}
.detail-desc {
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.6;
}
.detail-stats {
  display: flex;
  gap: 18px;
  margin-top: 8px;
  font-size: 13px;
  color: var(--text-secondary);
}
.detail-stats b {
  color: var(--color-primary);
}
.detail-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.toolbar-title {
  font-size: 15px;
  font-weight: 600;
}
.bvid-text {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}
.sm-btn {
  width: 26px;
  height: 26px;
  padding: 0;
  border: none;
  background: transparent;
  border-radius: 6px;
  color: var(--text-secondary);
}
.sm-btn:hover {
  background: var(--bg-hover);
  color: var(--text-primary);
}
.sm-btn.danger:hover {
  background: rgba(245, 108, 108, 0.1);
  color: #f56c6c;
}

/* ---------- 课程选择器 ---------- */
.picker-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.picker-hint {
  font-size: 12px;
  color: var(--text-secondary);
}
.picker-groups {
  max-height: 300px;
  overflow: auto;
  border: 1px solid var(--border-color);
  border-radius: 8px;
  padding: 8px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.group-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 6px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.group-count {
  background: var(--bg-hover);
  padding: 0 8px;
  border-radius: 10px;
  font-size: 12px;
  font-weight: 500;
  color: var(--text-secondary);
}
.group-courses {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.course-option {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
}
.course-option:hover {
  background: var(--bg-hover);
}
.course-option.added {
  opacity: 0.55;
  cursor: not-allowed;
}
.course-option.picked {
  background: var(--el-color-primary-light-9);
}
.option-bvid {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11px;
  color: var(--text-secondary);
  width: 110px;
  flex-shrink: 0;
}
.option-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.option-duration {
  color: var(--text-secondary);
  flex-shrink: 0;
}
.group-empty {
  font-size: 12px;
  color: var(--text-secondary);
  padding: 6px;
}
.pending-box {
  background: var(--bg-hover);
  border-radius: 8px;
  padding: 10px 12px;
}
.pending-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}
.pending-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-height: 140px;
  overflow: auto;
}
.pending-item {
  display: flex;
  align-items: center;
  gap: 8px;
  background: #fff;
  border-radius: 6px;
  padding: 5px 10px;
  font-size: 13px;
}
.pending-order {
  width: 18px;
  height: 18px;
  border-radius: 5px;
  background: var(--color-primary);
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  flex-shrink: 0;
}
.pending-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.pending-duration {
  color: var(--text-secondary);
}
.pending-actions {
  display: flex;
  gap: 2px;
}
.pending-empty {
  font-size: 12px;
  color: var(--text-secondary);
}

/* ---------- 预览 ---------- */
.preview-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.preview-head {
  display: flex;
  gap: 12px;
  align-items: center;
}
.preview-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: var(--bg-hover);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
}
.preview-title {
  font-size: 18px;
  font-weight: 700;
}
.preview-meta {
  display: flex;
  gap: 6px;
  margin-top: 6px;
  flex-wrap: wrap;
}
.preview-desc {
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.7;
}
.preview-stats {
  display: flex;
  gap: 18px;
  font-size: 13px;
  color: var(--text-secondary);
}
.preview-list-title {
  font-size: 14px;
  font-weight: 600;
}
.preview-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.preview-row {
  display: flex;
  align-items: center;
  gap: 10px;
  background: var(--bg-hover);
  border-radius: 8px;
  padding: 8px 12px;
  font-size: 13px;
}
</style>
