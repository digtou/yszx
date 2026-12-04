<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  auditQuestion,
  batchDeleteQuestions,
  batchQuestionStatus,
  changeQuestionStatus,
  confirmQuestionImport,
  createQuestion,
  deleteQuestion,
  difficultyLabel,
  DIFFICULTY_OPTIONS,
  downloadQuestionTemplate,
  exportQuestions,
  getQuestionDetail,
  getQuestionList,
  getQuestionStats,
  previewQuestionImport,
  resubmitQuestion,
  statusLabel,
  STATUS_OPTIONS,
  typeLabel,
  TYPE_OPTIONS,
  updateQuestion,
  type ImportPreview,
  type OptionInput,
  type QuestionDetail,
  type QuestionRow,
  type QuestionSaveRequest,
  type QuestionStats,
  type StageGroup,
} from '@/api/modules/questions'
import { formatDateTime } from '@/utils/format'

/**
 * 题库管理（需求 §4.3.3 / 04 §5.5 A-Q01~A-Q15）：
 * 统计卡 7 + 筛选（关键词/学科→阶段级联/题型/难度/状态）+ 状态机行操作
 * （审核通过/不通过、下架、上架→待审核、重新提交）+ 批量上下架/删除 +
 * 新增/编辑弹窗（选项按题型动态）+ 详情抽屉 + Excel 两段式导入 + 导出。
 * 状态机（附录 D）：新增/导入→待审核；审核通过→已上架；不通过→已驳回；
 * 上架=已下架→待审核（重新进审核队列）；下架=已上架→已下架；重新提交=已驳回→待审核。
 */
const loading = ref(false)
const stats = ref<QuestionStats | null>(null)
const rows = ref<QuestionRow[]>([])
const total = ref(0)
const filters = reactive({
  keyword: '',
  subjectId: undefined as number | undefined,
  stageId: undefined as number | undefined,
  type: undefined as number | undefined,
  difficulty: undefined as number | undefined,
  status: undefined as number | undefined,
})
const paging = reactive({ page: 1, pageSize: 10 })
const selectedIds = ref<number[]>([])

const statCards = [
  { key: 'total', label: '题目总数', icon: '📚', color: '#667eea' },
  { key: 'published', label: '已上架', icon: '✅', color: '#43e97b' },
  { key: 'pending', label: '待审核', icon: '⏳', color: '#fa709a' },
  { key: 'singleCount', label: '单选题', icon: '🅰️', color: '#4facfe' },
  { key: 'multiCount', label: '多选题', icon: '🔤', color: '#a18cd1' },
  { key: 'judgeCount', label: '判断题', icon: '⚖️', color: '#20c997' },
  { key: 'shortCount', label: '简答题', icon: '✍️', color: '#f093fb' },
] as const

function statValue(key: keyof QuestionStats): string {
  return stats.value ? String(stats.value[key]) : '--'
}

function hexToRgba(hex: string, alpha: number): string {
  const raw = hex.replace('#', '')
  const num = parseInt(raw, 16)
  return `rgba(${num >> 16}, ${(num >> 8) & 0xff}, ${num & 0xff}, ${alpha})`
}

/** 阶段字典（A-Q01 附带，D4-14：页面只依赖 question:*） */
const stageGroups = computed<StageGroup[]>(() => stats.value?.stages ?? [])

/** 当前筛选学科下的阶段选项 */
const stageOptions = computed(() => {
  if (filters.subjectId == null) {
    return stageGroups.value.flatMap((g) => g.stages)
  }
  return stageGroups.value.find((g) => g.subjectId === filters.subjectId)?.stages ?? []
})

async function loadAll(): Promise<void> {
  loading.value = true
  try {
    const [statData, pageData] = await Promise.all([
      getQuestionStats(),
      getQuestionList({
        keyword: filters.keyword.trim() || undefined,
        subjectId: filters.subjectId,
        stageId: filters.stageId,
        type: filters.type,
        difficulty: filters.difficulty,
        status: filters.status,
        page: paging.page,
        pageSize: paging.pageSize,
      }),
    ])
    stats.value = statData
    rows.value = pageData.list
    total.value = pageData.total
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  paging.page = 1
  loadAll()
}

function handleSubjectFilterChange(): void {
  filters.stageId = undefined
  handleSearch()
}

function resetFilters(): void {
  filters.keyword = ''
  filters.subjectId = undefined
  filters.stageId = undefined
  filters.type = undefined
  filters.difficulty = undefined
  filters.status = undefined
  paging.page = 1
  loadAll()
}

function handlePageChange(page: number): void {
  paging.page = page
  loadAll()
}

function handleSizeChange(size: number): void {
  paging.pageSize = size
  paging.page = 1
  loadAll()
}

/** 卡片勾选切换（卡片行列表替代表格后，选中态由维护的 id 集合驱动） */
function toggleSelect(id: number, checked: boolean): void {
  const set = new Set(selectedIds.value)
  if (checked) set.add(id)
  else set.delete(id)
  selectedIds.value = Array.from(set)
}

/** 全选/取消本页（替代原表头复选框） */
function toggleSelectAllPage(checked: boolean): void {
  const set = new Set(selectedIds.value)
  for (const row of rows.value) {
    if (checked) set.add(row.id)
    else set.delete(row.id)
  }
  selectedIds.value = Array.from(set)
}

const allPageSelected = computed(
  () => rows.value.length > 0 && rows.value.every((r) => selectedIds.value.includes(r.id)),
)

/** el-checkbox @change 回调（模板内联标注类型受限，收敛到具名函数） */
function onCardSelect(id: number, val: string | number | boolean): void {
  toggleSelect(id, val === true)
}

function onToggleAllPage(val: string | number | boolean): void {
  toggleSelectAllPage(val === true)
}

// ---------- 新增 / 编辑 ----------
const dialogVisible = ref(false)
const dialogSaving = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  stageId: undefined as number | undefined,
  type: 1,
  difficulty: 2,
  content: '',
  options: [] as OptionInput[],
  answer: '',
  analysis: '',
  tags: '',
})

const isChoiceType = computed(() => form.type === 1 || form.type === 2)

const rules: FormRules = {
  stageId: [{ required: true, message: '请选择所属阶段', trigger: 'change' }],
  content: [{ required: true, message: '请输入题干', trigger: 'blur' }],
  difficulty: [{ required: true, message: '请选择难度', trigger: 'change' }],
}

function ensureOptions(): void {
  if (isChoiceType.value && form.options.length < 2) {
    form.options = [
      { text: '', correct: false },
      { text: '', correct: false },
    ]
  }
}

function addOption(): void {
  if (form.options.length >= 6) return
  form.options.push({ text: '', correct: false })
}

function removeOption(index: number): void {
  form.options.splice(index, 1)
}

/**
 * 勾选/取消正确选项：单选互斥（勾选一个即清掉其余，可取消勾选）；
 * 多选独立开关（此前多选分支缺失导致无法勾选，Q-修复）。
 */
function toggleCorrect(index: number, value: boolean): void {
  if (form.type === 1) {
    form.options.forEach((opt, i) => {
      opt.correct = i === index ? value : false
    })
  } else {
    form.options[index].correct = value
  }
}

function openCreate(): void {
  editingId.value = null
  form.stageId = undefined
  form.type = 1
  form.difficulty = 2
  form.content = ''
  form.options = [
    { text: '', correct: false },
    { text: '', correct: false },
  ]
  form.answer = ''
  form.analysis = ''
  form.tags = ''
  dialogVisible.value = true
}

async function openEdit(row: QuestionRow): Promise<void> {
  editingId.value = row.id
  const detail = await getQuestionDetail(row.id)
  form.stageId = detail.stageId
  form.type = detail.type
  form.difficulty = detail.difficulty
  form.content = detail.content
  form.options = detail.options.map((o) => ({ text: o.optionText, correct: o.isCorrect }))
  // 简答题必须回填 answer（A-Q05 全量覆盖语义，未回填即视为清空）
  form.answer = detail.answer ?? ''
  form.analysis = detail.analysis ?? ''
  form.tags = detail.tags ?? ''
  dialogVisible.value = true
}

async function submitForm(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (isChoiceType.value) {
    const nonEmpty = form.options.filter((o) => o.text.trim())
    if (nonEmpty.length < 2) {
      ElMessage.error('单选/多选题至少填写 2 个选项')
      return
    }
    const correctCount = nonEmpty.filter((o) => o.correct).length
    if (form.type === 1 && correctCount !== 1) {
      ElMessage.error('单选题有且仅有 1 个正确选项')
      return
    }
    if (form.type === 2 && correctCount < 1) {
      ElMessage.error('多选题至少要有 1 个正确选项')
      return
    }
  }
  const payload: QuestionSaveRequest = {
    stageId: form.stageId!,
    type: form.type,
    difficulty: form.difficulty,
    content: form.content.trim(),
    options: isChoiceType.value
      ? form.options.filter((o) => o.text.trim()).map((o) => ({ text: o.text.trim(), correct: o.correct }))
      : null,
    answer: form.type === 3 || form.type === 4 ? form.answer || null : null,
    analysis: form.analysis.trim() || null,
    tags: form.tags.trim() || null,
  }
  dialogSaving.value = true
  try {
    if (editingId.value === null) {
      await createQuestion(payload)
      ElMessage.success('题目已提交，进入待审核')
    } else {
      await updateQuestion(editingId.value, payload)
      ElMessage.success('保存成功（状态保持不变）')
    }
    dialogVisible.value = false
    await loadAll()
  } finally {
    dialogSaving.value = false
  }
}

// ---------- 状态机操作 ----------
function handleDelete(row: QuestionRow): void {
  ElMessageBox.confirm(`删除后不可恢复，确定要删除题目 #${row.id} 吗？`, '提示', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'error',
  })
    .then(async () => {
      await deleteQuestion(row.id)
      ElMessage.success('删除成功')
      await loadAll()
    })
    .catch(() => {})
}

function handleOffline(row: QuestionRow): void {
  ElMessageBox.confirm('确定要下架该题目吗？下架后可重新编辑或上架。', '提示', {
    confirmButtonText: '下架',
    cancelButtonText: '取消',
    type: 'warning',
  })
    .then(async () => {
      await changeQuestionStatus(row.id, 'off')
      ElMessage.success('题目已下架')
      await loadAll()
    })
    .catch(() => {})
}

function handleOnline(row: QuestionRow): void {
  ElMessageBox.confirm('确定要重新上架该题目吗？上架后将重新进入审核队列。', '提示', {
    confirmButtonText: '重新上架',
    cancelButtonText: '取消',
    type: 'warning',
  })
    .then(async () => {
      await changeQuestionStatus(row.id, 'on')
      ElMessage.success('已重新提交审核')
      await loadAll()
    })
    .catch(() => {})
}

function handleResubmit(row: QuestionRow): void {
  ElMessageBox.confirm('确定要重新提交审核吗？', '提示', {
    confirmButtonText: '重新提交',
    cancelButtonText: '取消',
    type: 'warning',
  })
    .then(async () => {
      await resubmitQuestion(row.id)
      ElMessage.success('已重新提交审核')
      await loadAll()
    })
    .catch(() => {})
}

// ---------- 审核 ----------
const auditVisible = ref(false)
const auditSaving = ref(false)
const auditRow = ref<QuestionRow | null>(null)
const auditPass = ref(true)
const auditReason = ref('')

function openAudit(row: QuestionRow, pass: boolean): void {
  auditRow.value = row
  auditPass.value = pass
  auditReason.value = ''
  auditVisible.value = true
}

async function submitAudit(): Promise<void> {
  if (!auditRow.value) return
  if (!auditPass.value && !auditReason.value.trim()) {
    ElMessage.error('审核不通过必须填写驳回原因')
    return
  }
  auditSaving.value = true
  try {
    await auditQuestion(auditRow.value.id, auditPass.value, auditReason.value.trim())
    ElMessage.success(auditPass.value ? '审核通过，题目已上架' : '已驳回')
    auditVisible.value = false
    await loadAll()
  } finally {
    auditSaving.value = false
  }
}

// ---------- 批量操作 ----------
async function handleBatchStatus(action: 'on' | 'off'): Promise<void> {
  const label = action === 'on' ? '批量上架' : '批量下架'
  await ElMessageBox.confirm(`确定要${label}选中的 ${selectedIds.value.length} 道题目吗？`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning',
  })
  const result = await batchQuestionStatus(selectedIds.value, action)
  ElMessage.success(`${label}完成：更新 ${result.updatedCount} 道、跳过 ${result.skippedCount} 道`)
  await loadAll()
}

async function handleBatchDelete(): Promise<void> {
  await ElMessageBox.confirm(
    `删除后不可恢复，确定要删除选中的 ${selectedIds.value.length} 道题目吗？`,
    '提示',
    { confirmButtonText: '删除', cancelButtonText: '取消', type: 'error' },
  )
  await batchDeleteQuestions(selectedIds.value)
  ElMessage.success('删除成功')
  await loadAll()
}

// ---------- 详情 ----------
const detailVisible = ref(false)
const detail = ref<QuestionDetail | null>(null)

async function openDetail(row: QuestionRow): Promise<void> {
  detail.value = await getQuestionDetail(row.id)
  detailVisible.value = true
}

// ---------- 批量导入（两段式） ----------
const importVisible = ref(false)
const importing = ref(false)
const preview = ref<ImportPreview | null>(null)
/** 导入行级校验错误（30005 fileErrors），展示在弹窗内便于按行修正 */
const importErrors = ref<Array<{ row: number; field: string; reason: string }>>([])

function openImport(): void {
  preview.value = null
  importErrors.value = []
  importVisible.value = true
}

async function handleFileChange(uploadFile: { raw?: File }): Promise<void> {
  const file = uploadFile.raw
  if (!file) return
  importing.value = true
  preview.value = null
  importErrors.value = []
  try {
    preview.value = await previewQuestionImport(file)
  } catch (err) {
    // 30005 整份拒绝：把 fileErrors 行级明细取出来展示（全局仅弹「导入校验失败」）
    const data = (err as { response?: { data?: { fileErrors?: Array<{ row: number; field: string; reason: string }> } } })
      ?.response?.data
    importErrors.value = data?.fileErrors ?? []
  } finally {
    importing.value = false
  }
}

async function handleConfirmImport(): Promise<void> {
  if (!preview.value) return
  importing.value = true
  try {
    const result = await confirmQuestionImport(preview.value.previewToken)
    ElMessage.success(`导入完成：共 ${result.totalCount} 道题目，进入待审核`)
    importVisible.value = false
    await loadAll()
  } finally {
    importing.value = false
  }
}

async function handleDownloadTemplate(): Promise<void> {
  await downloadQuestionTemplate()
  ElMessage.success('模板下载成功')
}

async function handleExport(): Promise<void> {
  await ElMessageBox.confirm('将按当前筛选条件导出题目 Excel（单次上限 1 万行），确定继续吗？', '提示', {
    confirmButtonText: '导出',
    cancelButtonText: '取消',
    type: 'warning',
  })
  await exportQuestions({
    keyword: filters.keyword.trim() || undefined,
    subjectId: filters.subjectId,
    stageId: filters.stageId,
    type: filters.type,
    difficulty: filters.difficulty,
    status: filters.status,
  })
  ElMessage.success('导出成功')
}

// ---------- 辅助 ----------
function statusTagType(status: number): 'success' | 'info' | 'warning' | 'danger' {
  if (status === 1) return 'success'
  if (status === 2) return 'info'
  if (status === 3) return 'warning'
  return 'danger'
}

function contentPreview(content: string): string {
  return content.length > 60 ? content.slice(0, 60) + '…' : content
}

onMounted(loadAll)
</script>

<template>
  <div class="page">
    <!-- 统计卡 7（A-Q01） -->
    <div class="stat-grid">
      <div v-for="item in statCards" :key="item.key" class="stat-card">
        <div class="stat-icon" :style="{ background: hexToRgba(item.color, 0.12) }">{{ item.icon }}</div>
        <div class="stat-info">
          <div class="stat-value">{{ statValue(item.key) }}</div>
          <div class="stat-label">{{ item.label }}</div>
        </div>
      </div>
    </div>

    <!-- 筛选栏 -->
    <el-card shadow="never" class="filter-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          placeholder="搜索题干..."
          clearable
          class="filter-keyword"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select
          v-model="filters.subjectId"
          placeholder="全部学科"
          clearable
          class="filter-select"
          @change="handleSubjectFilterChange"
        >
          <el-option v-for="g in stageGroups" :key="g.subjectId" :label="g.subjectName" :value="g.subjectId" />
        </el-select>
        <el-select v-model="filters.stageId" placeholder="全部阶段" clearable class="filter-select" @change="handleSearch">
          <el-option v-for="s in stageOptions" :key="s.id" :label="s.name" :value="s.id" />
        </el-select>
        <el-select v-model="filters.type" placeholder="全部题型" clearable class="filter-select" @change="handleSearch">
          <el-option v-for="o in TYPE_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
        <el-select v-model="filters.difficulty" placeholder="全部难度" clearable class="filter-select" @change="handleSearch">
          <el-option v-for="o in DIFFICULTY_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
        <el-select v-model="filters.status" placeholder="全部状态" clearable class="filter-select" @change="handleSearch">
          <el-option v-for="o in STATUS_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
        <el-button type="primary" @click="handleSearch"><el-icon><Search /></el-icon>查询</el-button>
        <el-button @click="resetFilters"><el-icon><RefreshLeft /></el-icon>重置</el-button>
        <div class="filter-actions">
          <el-button v-permission="'question:add'" type="primary" @click="openCreate">
            <el-icon><Plus /></el-icon>新增题目
          </el-button>
          <el-button v-permission="'question:import'" @click="openImport">
            <el-icon><Upload /></el-icon>导入Excel
          </el-button>
          <el-button v-permission="'question:export'" @click="handleExport">
            <el-icon><Download /></el-icon>导出Excel
          </el-button>
        </div>
      </div>
    </el-card>

    <!-- 批量操作 + 表格 -->
    <el-card shadow="never">
      <div class="batch-bar">
        <el-checkbox
          :model-value="allPageSelected"
          :disabled="rows.length === 0"
          @change="onToggleAllPage"
        >
          全选本页
        </el-checkbox>
        <span class="batch-info">已选择 <b>{{ selectedIds.length }}</b> 项</span>
        <el-button v-permission="'question:edit'" :disabled="!selectedIds.length" @click="handleBatchStatus('on')">
          <el-icon><Top /></el-icon>批量上架
        </el-button>
        <el-button v-permission="'question:edit'" :disabled="!selectedIds.length" @click="handleBatchStatus('off')">
          <el-icon><Bottom /></el-icon>批量下架
        </el-button>
        <el-button v-permission="'question:delete'" type="danger" plain :disabled="!selectedIds.length" @click="handleBatchDelete">
          <el-icon><Delete /></el-icon>批量删除
        </el-button>
      </div>

      <!-- 卡片行列表（参考学员端题库中心的白色圆角卡风格） -->
      <div v-loading="loading" class="question-cards">
        <el-empty v-if="!loading && rows.length === 0" description="没有找到匹配的题目" />
        <div
          v-for="row in rows"
          :key="row.id"
          class="question-card"
          :class="{ selected: selectedIds.includes(row.id) }"
        >
          <el-checkbox
            :model-value="selectedIds.includes(row.id)"
            @change="onCardSelect(row.id, $event)"
          />
          <div class="question-card-main">
            <div class="q-head">
              <span class="q-id">#{{ row.id }}</span>
              <span class="q-content" :title="row.content">{{ contentPreview(row.content) }}</span>
            </div>
            <div class="q-sub">
              <span class="q-badge q-type">{{ typeLabel(row.type) }}</span>
              <span class="q-badge" :class="`q-diff-${row.difficulty}`">
                {{ difficultyLabel(row.difficulty) }}
              </span>
              <el-tag :type="statusTagType(row.status)" size="small" effect="light">
                {{ statusLabel(row.status) }}
              </el-tag>
              <span class="stage-text" :title="`${row.subjectName} · ${row.stageName}`">
                📁 {{ row.subjectName }} · {{ row.stageName }}
              </span>
            </div>
            <div v-if="row.rejectReason" class="reject-reason">驳回原因：{{ row.rejectReason }}</div>
            <div class="q-foot">
              <span class="q-date">{{ formatDateTime(row.createdAt) }}</span>
              <div class="q-actions">
                <!-- 待审核：审核通过/不通过/编辑/删除 -->
                <template v-if="row.status === 3">
                  <el-button v-permission="'question:audit'" link type="success" @click="openAudit(row, true)">
                    <el-icon><CircleCheck /></el-icon>通过
                  </el-button>
                  <el-button v-permission="'question:audit'" link type="danger" @click="openAudit(row, false)">
                    <el-icon><CircleClose /></el-icon>不通过
                  </el-button>
                  <el-button v-permission="'question:edit'" link type="primary" @click="openEdit(row)">
                    <el-icon><EditPen /></el-icon>编辑
                  </el-button>
                  <el-button v-permission="'question:delete'" link type="danger" @click="handleDelete(row)">
                    <el-icon><Delete /></el-icon>删除
                  </el-button>
                </template>
                <!-- 已上架：下架 -->
                <template v-else-if="row.status === 1">
                  <el-button v-permission="'question:edit'" link type="warning" @click="handleOffline(row)">
                    <el-icon><Bottom /></el-icon>下架
                  </el-button>
                </template>
                <!-- 已下架：上架（→待审核）/编辑/删除 -->
                <template v-else-if="row.status === 2">
                  <el-button v-permission="'question:edit'" link type="success" @click="handleOnline(row)">
                    <el-icon><Top /></el-icon>上架
                  </el-button>
                  <el-button v-permission="'question:edit'" link type="primary" @click="openEdit(row)">
                    <el-icon><EditPen /></el-icon>编辑
                  </el-button>
                  <el-button v-permission="'question:delete'" link type="danger" @click="handleDelete(row)">
                    <el-icon><Delete /></el-icon>删除
                  </el-button>
                </template>
                <!-- 已驳回：重新提交/编辑/删除 -->
                <template v-else-if="row.status === 5">
                  <el-button v-permission="'question:edit'" link type="primary" @click="handleResubmit(row)">
                    <el-icon><RefreshRight /></el-icon>重新提交
                  </el-button>
                  <el-button v-permission="'question:edit'" link type="warning" @click="openEdit(row)">
                    <el-icon><EditPen /></el-icon>编辑
                  </el-button>
                  <el-button v-permission="'question:delete'" link type="danger" @click="handleDelete(row)">
                    <el-icon><Delete /></el-icon>删除
                  </el-button>
                </template>
                <!-- 详情入口始终可看 -->
                <el-button link type="info" @click="openDetail(row)">
                  <el-icon><View /></el-icon>详情
                </el-button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <el-pagination
        class="pager"
        background
        layout="total, sizes, prev, pager, next, jumper"
        :total="total"
        :current-page="paging.page"
        :page-size="paging.pageSize"
        :page-sizes="[10, 20, 50, 100]"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </el-card>

    <!-- 新增 / 编辑题目弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="editingId === null ? '新增题目' : '编辑题目'"
      width="680px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属阶段" prop="stageId">
          <el-select v-model="form.stageId" placeholder="请选择阶段" style="width: 100%">
            <el-option-group v-for="g in stageGroups" :key="g.subjectId" :label="g.subjectName">
              <el-option v-for="s in g.stages" :key="s.id" :label="s.name" :value="s.id" />
            </el-option-group>
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="题型" prop="type">
              <el-select v-model="form.type" style="width: 100%" @change="ensureOptions">
                <el-option v-for="o in TYPE_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="难度" prop="difficulty">
              <el-select v-model="form.difficulty" style="width: 100%">
                <el-option v-for="o in DIFFICULTY_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="题干" prop="content">
          <el-input v-model="form.content" type="textarea" :rows="3" placeholder="请输入题干" />
        </el-form-item>

        <!-- 选项（单选/多选） -->
        <el-form-item v-if="isChoiceType" label="选项">
          <div class="options-wrap">
            <div v-for="(opt, index) in form.options" :key="index" class="option-row">
              <span class="option-key">{{ String.fromCharCode(65 + index) }}</span>
              <el-input v-model="opt.text" :placeholder="`选项 ${String.fromCharCode(65 + index)}`" maxlength="500" />
              <el-checkbox
                :model-value="opt.correct"
                @update:model-value="(v: boolean) => toggleCorrect(index, v)"
              >
                正确
              </el-checkbox>
              <el-button
                v-if="form.options.length > 2"
                class="option-remove"
                link
                type="danger"
                @click="removeOption(index)"
              >
                <el-icon><Close /></el-icon>
              </el-button>
            </div>
            <el-button v-if="form.options.length < 6" class="add-option-btn" @click="addOption">
              <el-icon><Plus /></el-icon>添加选项
            </el-button>
          </div>
        </el-form-item>

        <!-- 答案（判断/简答） -->
        <el-form-item v-if="form.type === 3" label="正确答案">
          <el-radio-group v-model="form.answer">
            <el-radio value="正确">正确</el-radio>
            <el-radio value="错误">错误</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-else-if="form.type === 4" label="参考答案">
          <el-input
            v-model="form.answer"
            type="textarea"
            :rows="3"
            placeholder="参考答案原文（可留空）"
          />
        </el-form-item>

        <el-form-item label="解析">
          <el-input v-model="form.analysis" type="textarea" :rows="2" placeholder="选填" />
        </el-form-item>
        <el-form-item label="标签">
          <el-input v-model="form.tags" placeholder="多标签用逗号分隔，如 JavaSE基础,集合" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button type="primary" :loading="dialogSaving" @click="submitForm">
          <el-icon><Check /></el-icon>{{ editingId === null ? '提交审核' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 审核弹窗 -->
    <el-dialog v-model="auditVisible" title="审核题目" width="480px" destroy-on-close>
      <div v-if="auditRow" class="audit-body">
        <div class="audit-content">{{ auditRow.content }}</div>
        <el-radio-group v-model="auditPass" class="audit-choice">
          <el-radio :value="true">审核通过（上架）</el-radio>
          <el-radio :value="false">不通过（驳回）</el-radio>
        </el-radio-group>
        <el-input
          v-if="!auditPass"
          v-model="auditReason"
          type="textarea"
          :rows="3"
          placeholder="请填写驳回原因（必填）"
          maxlength="255"
          show-word-limit
          class="audit-reason"
        />
      </div>
      <template #footer>
        <el-button @click="auditVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button :type="auditPass ? 'success' : 'danger'" :loading="auditSaving" @click="submitAudit">
          <el-icon><Check /></el-icon>{{ auditPass ? '通过并上架' : '确认驳回' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" title="题目详情" size="560px">
      <div v-if="detail" class="detail-body">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="题目ID">{{ detail.id }}</el-descriptions-item>
          <el-descriptions-item label="所属阶段">{{ detail.subjectName }}·{{ detail.stageName }}</el-descriptions-item>
          <el-descriptions-item label="题型">{{ typeLabel(detail.type) }}</el-descriptions-item>
          <el-descriptions-item label="难度">{{ difficultyLabel(detail.difficulty) }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusTagType(detail.status)" size="small">{{ statusLabel(detail.status) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.rejectReason" label="驳回原因">
            {{ detail.rejectReason }}
          </el-descriptions-item>
          <el-descriptions-item label="题干">{{ detail.content }}</el-descriptions-item>
        </el-descriptions>

        <!-- 选项 -->
        <div v-if="detail.options.length" class="detail-section">
          <div class="section-title">选项</div>
          <div v-for="opt in detail.options" :key="opt.optionKey" class="detail-option">
            <el-tag v-if="opt.isCorrect" type="success" size="small" effect="light">正确</el-tag>
            <span class="option-key">{{ opt.optionKey }}.</span>
            <span>{{ opt.optionText }}</span>
          </div>
        </div>

        <!-- 答案（判断/简答） -->
        <div v-if="detail.answer" class="detail-section">
          <div class="section-title">{{ detail.type === 4 ? '参考答案' : '正确答案' }}</div>
          <div class="answer-text">{{ detail.answer }}</div>
        </div>

        <!-- 解析 -->
        <div v-if="detail.analysis" class="detail-section">
          <div class="section-title">解析</div>
          <div class="analysis-text">{{ detail.analysis }}</div>
        </div>

        <!-- 标签 -->
        <div v-if="detail.tags" class="detail-section">
          <div class="section-title">标签</div>
          <div class="detail-tags">
            <el-tag v-for="tag in detail.tags.split(',')" :key="tag" size="small" effect="plain">{{ tag }}</el-tag>
          </div>
        </div>

        <!-- 答题统计 -->
        <div class="detail-section">
          <div class="section-title">答题统计</div>
          <div class="stat-line">
            <span>已作答 <b>{{ detail.doneCount }}</b> 次</span>
            <span>答对 <b>{{ detail.correctCount }}</b> 次</span>
            <span>正确率 <b>{{ detail.accuracyRate }}%</b></span>
          </div>
        </div>
      </div>
    </el-drawer>

    <!-- 批量导入弹窗（两段式） -->
    <el-dialog v-model="importVisible" title="批量导入题目" width="780px" destroy-on-close>
      <div class="import-body">
        <div class="import-toolbar">
          <el-upload
            :show-file-list="false"
            :auto-upload="false"
            accept=".xlsx,.xls"
            :on-change="handleFileChange"
          >
            <el-button :loading="importing"><el-icon><Upload /></el-icon>选择 Excel 文件</el-button>
          </el-upload>
          <el-button @click="handleDownloadTemplate"><el-icon><Download /></el-icon>下载导入模板</el-button>
          <span class="import-hint">支持 .xlsx / .xls，≤5MB，≤500 行；表头：题干/阶段/题型/难度/选项A~F/正确答案/解析/标签</span>
        </div>

        <!-- 行级校验错误明细（30005 整份拒绝） -->
        <el-alert
          v-if="importErrors.length"
          type="error"
          :closable="false"
          class="import-summary"
          show-icon
        >
          <template #title>
            导入校验失败（共 {{ importErrors.length }} 处错误），请修正后重新上传：
          </template>
        </el-alert>
        <div v-if="importErrors.length" class="import-errors">
          <div v-for="(err, index) in importErrors" :key="index" class="error-item">
            第 {{ err.row }} 行「{{ err.field }}」：{{ err.reason }}
          </div>
        </div>

        <template v-if="preview">
          <el-alert type="success" :closable="false" class="import-summary" show-icon>
            <template #title>
              「{{ preview.fileName }}」共 {{ preview.totalCount }} 道题目，导入后状态为「待审核」，警告 {{ preview.warningCount }} 条
            </template>
          </el-alert>

          <el-table :data="preview.rows" size="small" max-height="280" class="import-table">
            <el-table-column prop="row" label="行号" width="70" align="center" />
            <el-table-column prop="content" label="题干" min-width="180" />
            <el-table-column prop="stageName" label="阶段" width="140">
              <template #default="{ row }">{{ row.subjectName }}·{{ row.stageName }}</template>
            </el-table-column>
            <el-table-column prop="typeLabel" label="题型" width="70" align="center" />
            <el-table-column prop="difficultyLabel" label="难度" width="70" align="center" />
            <el-table-column label="选项" width="70" align="center">
              <template #default="{ row }">{{ row.optionCount > 0 ? row.optionCount + ' 项' : '—' }}</template>
            </el-table-column>
            <el-table-column prop="answerSummary" label="答案" min-width="100" />
          </el-table>

          <div v-if="preview.warnings.length" class="import-warnings">
            <div class="warnings-title">警告明细（警告行仍会照常导入）</div>
            <div v-for="w in preview.warnings" :key="w.row" class="warning-item">第 {{ w.row }} 行：{{ w.reason }}</div>
          </div>
        </template>
      </div>
      <template #footer>
        <el-button @click="importVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button type="success" :loading="importing" :disabled="!preview" @click="handleConfirmImport">
          <el-icon><Check /></el-icon>确认导入
        </el-button>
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

/* ---------- 统计卡 ---------- */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 12px;
}
.stat-card {
  display: flex;
  align-items: center;
  gap: 12px;
  background: #fff;
  border-radius: 12px;
  padding: 14px 16px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
}
.stat-icon {
  width: 42px;
  height: 42px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  flex-shrink: 0;
}
.stat-value {
  font-size: 20px;
  font-weight: 700;
}
.stat-label {
  font-size: 12px;
  color: var(--text-secondary);
  margin-top: 2px;
}

/* ---------- 筛选栏 ---------- */
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
}
.filter-keyword {
  width: 200px;
}
.filter-select {
  width: 140px;
}
.filter-actions {
  margin-left: auto;
  display: flex;
  gap: 10px;
}

/* ---------- 批量操作 ---------- */
.batch-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}
.batch-info {
  color: var(--text-secondary);
  font-size: 13px;
}
.batch-info b {
  color: var(--color-primary);
}

/* ---------- 题目卡片行列表（参考学员端题库中心卡片风格） ---------- */
.question-cards {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 220px;
}
.question-card {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  background: #fff;
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 16px 20px;
  transition:
    box-shadow 0.2s,
    border-color 0.2s;
}
.question-card:hover {
  box-shadow: 0 6px 18px rgba(0, 0, 0, 0.06);
}
.question-card.selected {
  border-color: var(--color-primary);
  background: rgba(102, 126, 234, 0.03);
}
.question-card :deep(.el-checkbox) {
  margin-top: 2px;
}
.question-card-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.q-head {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.q-id {
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
  background: var(--bg-hover);
  padding: 2px 8px;
  border-radius: 6px;
}
.q-content {
  flex: 1;
  min-width: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.6;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.q-sub {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex-wrap: wrap;
}
.q-badge {
  padding: 2px 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
}
.q-type {
  background: rgba(102, 126, 234, 0.1);
  color: var(--color-primary);
}
.q-diff-1 {
  background: rgba(103, 194, 58, 0.14);
  color: #67c23a;
}
.q-diff-2 {
  background: rgba(230, 162, 60, 0.14);
  color: #e6a23c;
}
.q-diff-3 {
  background: rgba(245, 108, 108, 0.12);
  color: #f56c6c;
}
.stage-text {
  font-size: 12px;
  color: var(--text-secondary);
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.reject-reason {
  font-size: 12px;
  color: var(--el-color-danger);
}
.q-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding-top: 6px;
  border-top: 1px dashed var(--border-color);
}
.q-date {
  font-size: 12px;
  color: var(--text-secondary);
}
.q-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 2px;
  flex-wrap: wrap;
}
.pager {
  margin-top: 16px;
  justify-content: flex-end;
}

/* ---------- 选项编辑 ---------- */
.options-wrap {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.option-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.option-key {
  width: 22px;
  height: 22px;
  border-radius: 6px;
  background: var(--bg-hover);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
  flex-shrink: 0;
}
.option-remove {
  flex-shrink: 0;
}
.add-option-btn {
  align-self: flex-start;
  border: 1.5px dashed var(--border-color);
  border-radius: 8px;
  background: transparent;
  color: var(--text-secondary);
}

/* ---------- 审核弹窗 ---------- */
.audit-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.audit-content {
  background: var(--bg-hover);
  border-radius: 8px;
  padding: 12px;
  line-height: 1.6;
  max-height: 140px;
  overflow: auto;
}
.audit-choice {
  /* 上架（通过）与驳回收在同一排 */
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: center;
  gap: 36px;
}
.audit-reason {
  width: 100%;
}

/* ---------- 详情 ---------- */
.detail-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.detail-section {
  border-top: 1px solid var(--border-color);
  padding-top: 12px;
}
.section-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 8px;
}
.detail-option {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 0;
  font-size: 14px;
}
.answer-text {
  background: var(--bg-hover);
  border-radius: 8px;
  padding: 10px 12px;
  line-height: 1.7;
  white-space: pre-wrap;
}
.analysis-text {
  color: var(--text-secondary);
  line-height: 1.7;
  white-space: pre-wrap;
}
.detail-tags {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.stat-line {
  display: flex;
  gap: 20px;
  font-size: 13px;
  color: var(--text-secondary);
}
.stat-line b {
  color: var(--color-primary);
}

/* ---------- 导入 ---------- */
.import-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.import-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
}
.import-hint {
  font-size: 12px;
  color: var(--text-secondary);
}
.import-errors {
  border: 1px solid var(--el-color-danger-light-7);
  background: var(--el-color-danger-light-9);
  border-radius: 8px;
  padding: 10px 14px;
  max-height: 160px;
  overflow: auto;
}
.error-item {
  font-size: 12px;
  color: var(--el-color-danger);
  line-height: 1.8;
}
.import-warnings {
  border: 1px solid var(--el-color-warning-light-7);
  background: var(--el-color-warning-light-9);
  border-radius: 8px;
  padding: 10px 14px;
  max-height: 120px;
  overflow: auto;
}
.warnings-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-color-warning);
  margin-bottom: 6px;
}
.warning-item {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.8;
}
</style>
