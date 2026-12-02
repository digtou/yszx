<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  confirmInterviewImport,
  createInterviewQuestion,
  deleteInterviewQuestion,
  difficultyLabel,
  DIFFICULTY_OPTIONS,
  downloadInterviewTemplate,
  getInterviewQuestionDetail,
  getInterviewQuestionList,
  previewInterviewImport,
  sourceText,
  updateInterviewQuestion,
  type ImportPreview,
  type InterviewQuestionDetail,
  type InterviewQuestionRow,
} from '@/api/modules/interviewQuestions'
import { getSubjectCards, type SubjectCard } from '@/api/modules/subjects'
import { formatDateTime } from '@/utils/format'

/**
 * 面试题库管理（04 §5.6 A-I01~A-I05、A-I07、A-I08、A-I15）。
 * 主题自由输入（D4-20）、筛选文本模糊匹配（D4-21）；学科字典复用 A-S02（D4-22）。
 * 无上架/下架入口（status 恒为已上架，D3-2）；检索测试与主题维护本轮不做（D4-21）。
 */

// ---------- 列表 ----------
const loading = ref(false)
const rows = ref<InterviewQuestionRow[]>([])
const total = ref(0)
const paging = reactive({ page: 1, pageSize: 10 })

const filters = reactive({
  keyword: '',
  subjectId: undefined as number | undefined,
  topic: '',
  difficulty: undefined as number | undefined,
})

/** 学科字典（A-S02 复用，D4-22） */
const subjects = ref<SubjectCard[]>([])

async function loadAll(): Promise<void> {
  loading.value = true
  try {
    const pageData = await getInterviewQuestionList({
      keyword: filters.keyword.trim() || undefined,
      subjectId: filters.subjectId,
      topic: filters.topic.trim() || undefined,
      difficulty: filters.difficulty,
      page: paging.page,
      pageSize: paging.pageSize,
    })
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

function resetFilters(): void {
  filters.keyword = ''
  filters.subjectId = undefined
  filters.topic = ''
  filters.difficulty = undefined
  handleSearch()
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

// ---------- 新增 / 编辑（全量覆盖） ----------
const dialogVisible = ref(false)
const dialogSaving = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  subjectId: undefined as number | undefined,
  content: '',
  referenceAnswer: '',
  topic: '',
  difficulty: 2,
  tags: '',
})

const rules: FormRules = {
  subjectId: [{ required: true, message: '请选择所属学科', trigger: 'change' }],
  content: [{ required: true, message: '请输入题干', trigger: 'blur' }],
  difficulty: [{ required: true, message: '请选择难度', trigger: 'change' }],
}

function openCreate(): void {
  editingId.value = null
  form.subjectId = undefined
  form.content = ''
  form.referenceAnswer = ''
  form.topic = ''
  form.difficulty = 2
  form.tags = ''
  dialogVisible.value = true
}

async function openEdit(row: InterviewQuestionRow): Promise<void> {
  // 全量覆盖语义（A-I04）：必须回填全部字段，未填即视为清空
  const detail = await getInterviewQuestionDetail(row.id)
  editingId.value = detail.id
  form.subjectId = detail.subjectId
  form.content = detail.content
  form.referenceAnswer = detail.referenceAnswer ?? ''
  form.topic = detail.topic ?? ''
  form.difficulty = detail.difficulty
  form.tags = detail.tags.join(',')
  dialogVisible.value = true
}

async function handleSave(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  dialogSaving.value = true
  try {
    const payload = {
      subjectId: form.subjectId!,
      content: form.content.trim(),
      referenceAnswer: form.referenceAnswer.trim() || null,
      topic: form.topic.trim() || null,
      difficulty: form.difficulty,
      tags: form.tags.trim() || null,
    }
    if (editingId.value === null) {
      await createInterviewQuestion(payload)
      ElMessage.success('已录入题目')
    } else {
      await updateInterviewQuestion(editingId.value, payload)
      ElMessage.success('保存成功')
    }
    dialogVisible.value = false
    loadAll()
  } finally {
    dialogSaving.value = false
  }
}

// ---------- 详情 ----------
const detailVisible = ref(false)
const detail = ref<InterviewQuestionDetail | null>(null)

async function openDetail(row: InterviewQuestionRow): Promise<void> {
  detail.value = await getInterviewQuestionDetail(row.id)
  detailVisible.value = true
}

/** 参考答案为空时的说法按来路区分 */
function noAnswerText(d: InterviewQuestionDetail): string {
  return d.sourceType === 2
    ? '（录入时没有填参考答案）'
    : '（导入时这道题的「参考答案」列是空的）'
}

/** 详情里的来源一行：手工录入的题没有源文档与行号，如实说 */
function detailSourceText(d: InterviewQuestionDetail): string {
  if (d.sourceType === 2) {
    return '✍️ 手工录入（无来源文档，也没有源文件行号）'
  }
  return `${d.subjectName} / ${d.sourceDocName ?? '—'} 第 ${d.sourceSeq ?? '—'} 题`
}

async function editFromDetail(): Promise<void> {
  if (!detail.value) return
  const row = { id: detail.value.id } as InterviewQuestionRow
  detailVisible.value = false
  await openEdit(row)
}

// ---------- 删除 ----------
async function handleDelete(row: InterviewQuestionRow): Promise<void> {
  // 删除提示按来源区分：导入的 Excel 系统不留存，删了只能重新整理导入
  const tip =
    row.sourceType === 2
      ? '确定要删除这道题吗？这是手工录入的题，系统里没有源文档，删掉就找不回来了。'
      : '确定要删除这道题吗？导入的 Excel 文件系统不留存，删掉之后没法按原表回滚，只能再整理一次重新导入。'
  await ElMessageBox.confirm(tip, '删除确认', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'warning',
  })
  await deleteInterviewQuestion(row.id)
  ElMessage.success('删除成功')
  loadAll()
}

// ---------- 导入（两段式） ----------
const importVisible = ref(false)
const importing = ref(false)
const preview = ref<ImportPreview | null>(null)
const importErrors = ref<Array<{ row: number; field: string; reason: string }>>([])

function openImport(): void {
  preview.value = null
  importErrors.value = []
  importVisible.value = true
}

async function handlePreview(file: File): Promise<void> {
  if (!/\.(xlsx|xls)$/i.test(file.name)) {
    ElMessage.warning('只支持 Excel（.xlsx / .xls）文件')
    return
  }
  importing.value = true
  try {
    preview.value = await previewInterviewImport(file)
    importErrors.value = []
  } catch (err) {
    preview.value = null
    importErrors.value =
      (err as { response?: { data?: { fileErrors?: Array<{ row: number; field: string; reason: string }> } } })
        ?.response?.data?.fileErrors ?? []
  } finally {
    importing.value = false
  }
}

/** el-upload 选择文件后触发解析预览 */
function handleUploadChange(uploadFile: { raw?: File }): void {
  if (uploadFile.raw) {
    handlePreview(uploadFile.raw)
  }
}

async function handleConfirmImport(): Promise<void> {
  if (!preview.value) return
  importing.value = true
  try {
    const result = await confirmInterviewImport(preview.value.previewToken)
    ElMessage.success(`导入成功，共 ${result.totalCount} 道面试题`)
    importVisible.value = false
    loadAll()
  } finally {
    importing.value = false
  }
}

function formatFileSize(bytes: number): string {
  if (!bytes) return '0KB'
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))}KB`
  return `${(bytes / 1024 / 1024).toFixed(1)}MB`
}

// ---------- 来源标记 ----------
function originMark(row: InterviewQuestionRow): boolean {
  return row.sourceType === 2
}

onMounted(() => {
  loadAll()
  getSubjectCards()
    .then((data) => {
      subjects.value = data
    })
    .catch(() => {
      // 学科字典缺失不阻塞页面主体（D4-22 已知代价）：筛选与表单学科项不可用
    })
})
</script>

<template>
  <div class="page">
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
          @change="handleSearch"
        >
          <el-option v-for="s in subjects" :key="s.id" :label="s.name" :value="s.id" />
        </el-select>
        <el-input
          v-model="filters.topic"
          placeholder="主题（模糊匹配）"
          clearable
          class="filter-topic"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        />
        <el-select
          v-model="filters.difficulty"
          placeholder="全部难度"
          clearable
          class="filter-select"
          @change="handleSearch"
        >
          <el-option v-for="o in DIFFICULTY_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
        <el-button type="primary" @click="handleSearch"><el-icon><Search /></el-icon>查询</el-button>
        <el-button @click="resetFilters"><el-icon><RefreshLeft /></el-icon>重置</el-button>
        <div class="filter-actions">
          <el-button v-permission="'interviewbank:edit'" @click="openImport">
            <el-icon><Upload /></el-icon>导入 Excel
          </el-button>
          <el-button v-permission="'interviewbank:edit'" type="primary" @click="openCreate">
            <el-icon><Plus /></el-icon>录入题目
          </el-button>
        </div>
      </div>
    </el-card>

    <!-- 列表 -->
    <el-card shadow="never">
      <el-table v-loading="loading" :data="rows" empty-text="没有符合条件的题目">
        <el-table-column label="题目" min-width="120">
          <template #default="{ row }">
            <div class="question-cell">
              <div class="question-head">
                <span class="question-seq">#{{ row.id }}</span>
                <el-tag v-if="originMark(row)" size="small" type="success" effect="plain" class="origin-tag">
                  手工录入
                </el-tag>
                <span class="question-content">{{ row.content }}</span>
              </div>
              <div v-if="row.tags.length" class="tag-row">
                <el-tag v-for="t in row.tags" :key="t" size="small" effect="plain">{{ t }}</el-tag>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="学科" width="160">
          <template #default="{ row }">{{ row.subjectName || '—' }}</template>
        </el-table-column>
        <el-table-column label="来源" width="190">
          <template #default="{ row }">
            <div class="source-cell">
              <div>{{ sourceText(row).main }}</div>
              <div v-if="sourceText(row).sub" class="source-sub">{{ sourceText(row).sub }}</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="难度" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.difficulty === 1 ? 'success' : row.difficulty === 3 ? 'danger' : 'warning'" size="small">
              {{ difficultyLabel(row.difficulty) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="主题" width="240">
          <template #default="{ row }">
            <el-tag v-if="row.topic" size="small" effect="light">{{ row.topic }}</el-tag>
            <el-tag v-else size="small" type="warning" effect="plain">未分类</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <div class="action-buttons">
              <el-button link type="info" @click="openDetail(row)"><el-icon><View /></el-icon>详情</el-button>
              <el-button v-permission="'interviewbank:edit'" link type="primary" @click="openEdit(row)">
                <el-icon><EditPen /></el-icon>编辑
              </el-button>
              <el-button v-permission="'interviewbank:delete'" link type="danger" @click="handleDelete(row)">
                <el-icon><Delete /></el-icon>删除
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="pager"
        background
        layout="total, sizes, prev, pager, next, jumper"
        :total="total"
        :current-page="paging.page"
        :page-size="paging.pageSize"
        :page-sizes="[10, 20, 50]"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </el-card>

    <!-- 录入 / 编辑题目弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="editingId === null ? '录入题目' : '编辑题目'"
      width="680px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属学科" prop="subjectId">
          <el-select v-model="form.subjectId" placeholder="请选择学科" style="width: 100%">
            <el-option v-for="s in subjects" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="题干" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="3"
            maxlength="2000"
            placeholder="题干会直接拿去提问与语音播报，别写「1.」这类题号前缀"
          />
        </el-form-item>
        <el-form-item label="参考答案">
          <el-input
            v-model="form.referenceAnswer"
            type="textarea"
            :rows="4"
            placeholder="参考答案是 AI 判定的唯一依据；可以留空，但留空后这道题的评语只会说「未作答」"
          />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="主题">
              <el-input
                v-model="form.topic"
                maxlength="50"
                placeholder="留空即未分类；直接输入主题"
              />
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
        <el-form-item label="标签">
          <el-input v-model="form.tags" placeholder="多个标签用逗号分隔，可留空" maxlength="255" />
        </el-form-item>
        <div class="form-tips">
          主题直接手输，留空即「未分类」，最多 50 字。<br />
          所有字段都可改，校验与录入一致：学科与题干必填。<br />
          来源列只讲出处：编辑不会改变来源记录，Excel 来的题仍标原文件与行号，手工录入的仍标「✍️ 手工录入」。
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="dialogSaving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <!-- 题目详情弹窗 -->
    <el-dialog v-model="detailVisible" title="题目详情" width="680px" destroy-on-close>
      <template v-if="detail">
        <div class="detail-meta">
          <el-tag v-if="detail.topic" size="small" effect="light">{{ detail.topic }}</el-tag>
          <el-tag v-else size="small" type="warning" effect="plain">未分类</el-tag>
          <el-tag
            :type="detail.difficulty === 1 ? 'success' : detail.difficulty === 3 ? 'danger' : 'warning'"
            size="small"
          >
            {{ difficultyLabel(detail.difficulty) }}
          </el-tag>
          <el-tag v-for="t in detail.tags" :key="t" size="small" effect="plain">{{ t }}</el-tag>
        </div>
        <div class="detail-section">
          <div class="detail-title">题干</div>
          <div class="detail-content">{{ detail.content }}</div>
        </div>
        <div class="detail-section">
          <div class="detail-title">参考答案</div>
          <div v-if="detail.referenceAnswer" class="detail-content">{{ detail.referenceAnswer }}</div>
          <div v-else class="detail-empty">{{ noAnswerText(detail) }}</div>
        </div>
        <div class="detail-section">
          <div class="detail-title">来源</div>
          <div class="detail-content">{{ detailSourceText(detail) }}</div>
        </div>
        <div class="detail-section">
          <div class="detail-time">
            创建于 {{ formatDateTime(detail.createdAt) }} · 最近修改于 {{ formatDateTime(detail.updatedAt) }}
          </div>
        </div>
      </template>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button v-permission="'interviewbank:edit'" type="primary" @click="editFromDetail">编辑</el-button>
      </template>
    </el-dialog>

    <!-- 导入弹窗（两段式：上传预览 → 确认入库） -->
    <el-dialog v-model="importVisible" title="批量导入面试题" width="780px" destroy-on-close>
      <div class="import-body">
        <div class="import-template">
          <span>按模板整理题目，表头 6 列：所属学科、题干、难度、主题、标签、参考答案，列顺序可以调。</span>
          <el-button link type="primary" class="template-link" @click="downloadInterviewTemplate">
            <el-icon><Download /></el-icon>下载导入模板
          </el-button>
        </div>

        <div class="import-toolbar">
          <el-upload
            :auto-upload="false"
            :show-file-list="false"
            accept=".xlsx,.xls"
            :on-change="handleUploadChange"
          >
            <el-button :loading="importing"><el-icon><Upload /></el-icon>选择 Excel 文件</el-button>
          </el-upload>
          <span class="import-hint">
            支持 .xlsx / .xls，≤5MB，≤500 行，只读第一个工作表；必填只有「所属学科」和「题干」。
          </span>
        </div>

        <!-- 行级错误明细 -->
        <el-alert
          v-if="importErrors.length"
          type="error"
          :closable="false"
          class="import-summary"
          show-icon
          :title="`导入校验失败（共 ${importErrors.length} 处错误），请修正后重新上传：`"
        />
        <div v-if="importErrors.length" class="import-errors">
          <div v-for="(err, index) in importErrors" :key="index" class="error-item">
            第 {{ err.row }} 行「{{ err.field }}」：{{ err.reason }}
          </div>
        </div>

        <!-- 预览 -->
        <template v-if="preview">
          <el-alert type="success" :closable="false" class="import-summary" show-icon>
            <template #title>
              文件「{{ preview.fileName }}」（{{ formatFileSize(preview.fileSize) }}）共
              {{ preview.totalCount }} 道题，涉及 {{ preview.subjectSummary.length }} 个学科：
              <el-tag
                v-for="s in preview.subjectSummary"
                :key="s.subjectId"
                size="small"
                class="subject-chip"
              >
                {{ s.subjectName }} · {{ s.count }} 道
              </el-tag>
            </template>
          </el-alert>

          <el-table :data="preview.rows" size="small" max-height="280" class="import-table">
            <el-table-column prop="row" label="行号" width="60" />
            <el-table-column prop="subjectName" label="所属学科" width="150" />
            <el-table-column prop="content" label="题干" min-width="200" show-overflow-tooltip />
            <el-table-column label="难度" width="70">
              <template #default="{ row }">{{ difficultyLabel(row.difficulty) }}</template>
            </el-table-column>
            <el-table-column label="主题" width="120">
              <template #default="{ row }">{{ row.topic || '未分类' }}</template>
            </el-table-column>
            <el-table-column prop="tags" label="标签" width="140" show-overflow-tooltip />
          </el-table>
          <div v-if="preview.totalCount > preview.rows.length" class="import-more">
            仅展示前 {{ preview.rows.length }} 行，共 {{ preview.totalCount }} 行
          </div>

          <div v-if="preview.warningCount" class="import-warnings">
            <strong>有 {{ preview.warningCount }} 条提醒</strong>（不影响导入，这些行照常入库）：
            <div v-for="(w, index) in preview.warnings" :key="index">第 {{ w.row }} 行：{{ w.reason }}</div>
          </div>

          <div class="form-tips">
            主题、难度、标签逐行按文件里的值入库，不再整份统一指定。<br />
            这 {{ preview.totalCount }} 道题确认后直接入库，来源只记文件名与所在行号，上传的文件系统不留存。<br />
            只要有一行校验不通过，整份文件都不会入库，改好再传一次即可。
          </div>
        </template>
      </div>
      <template #footer>
        <el-button @click="importVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button
          type="success"
          :loading="importing"
          :disabled="!preview"
          @click="handleConfirmImport"
        >
          开始导入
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
.filter-topic {
  width: 170px;
}
.filter-actions {
  margin-left: auto;
  display: flex;
  gap: 10px;
}

/* ---------- 列表 ---------- */
.question-cell {
  padding: 2px 0;
}
.question-head {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}
.question-seq {
  flex: none;
  font-size: 12px;
  color: var(--text-secondary, #909399);
  font-family: Consolas, Monaco, monospace;
  padding-top: 2px;
}
.origin-tag {
  flex: none;
}
.question-content {
  font-size: 14px;
  line-height: 1.6;
  word-break: break-word;
}
.tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
}
.source-cell {
  font-size: 13px;
  line-height: 1.6;
}
.source-sub {
  font-size: 12px;
  color: var(--text-secondary, #909399);
}
/* 操作列：三个按钮强制一行显示，收紧间距避免换行 */
.action-buttons {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 8px;
}
.action-buttons :deep(.el-button + .el-button) {
  margin-left: 0;
}
.pager {
  margin-top: 16px;
  justify-content: flex-end;
}

/* ---------- 录入 / 详情 ---------- */
.form-tips {
  padding: 12px 16px;
  background: var(--bg-page, #f5f7fa);
  border-radius: 8px;
  font-size: 12px;
  color: var(--text-secondary, #909399);
  line-height: 1.8;
}
.detail-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 20px;
}
.detail-section + .detail-section {
  margin-top: 20px;
}
.detail-title {
  font-size: 13px;
  color: var(--text-secondary, #909399);
  margin-bottom: 6px;
}
.detail-content {
  font-size: 14px;
  line-height: 1.8;
  white-space: pre-wrap;
  word-break: break-word;
}
.detail-empty {
  font-size: 14px;
  color: var(--text-secondary, #c0c4cc);
}
.detail-time {
  font-size: 12px;
  color: var(--text-secondary, #909399);
}

/* ---------- 导入 ---------- */
.import-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.import-template {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 14px;
  background: #f0f7ff;
  border: 1px solid #d6e9ff;
  border-radius: 8px;
  font-size: 13px;
  color: var(--text-secondary, #606266);
}
.template-link {
  white-space: nowrap;
}
.import-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
}
.import-hint {
  font-size: 12px;
  color: var(--text-secondary, #909399);
}
.import-errors {
  max-height: 180px;
  overflow: auto;
  padding: 10px 14px;
  background: #fef0f0;
  border: 1px solid #fbc4c4;
  border-radius: 8px;
  font-size: 12px;
  color: #f56c6c;
  line-height: 1.9;
}
.error-item {
  word-break: break-word;
}
.subject-chip {
  margin: 0 4px;
}
.import-warnings {
  padding: 10px 14px;
  background: #fdf6ec;
  border: 1px solid #faecd8;
  border-radius: 8px;
  font-size: 12px;
  color: #b88230;
  line-height: 1.8;
}
.import-more {
  margin-top: 8px;
  font-size: 12px;
  color: var(--text-secondary, #909399);
  text-align: center;
}
</style>
