<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  createStage,
  createSubject,
  deleteStage,
  deleteSubject,
  getSubjectCards,
  getSubjectStats,
  sortStage,
  sortSubject,
  updateStage,
  updateStageStatus,
  updateSubject,
  type SortRequest,
  type StageItem,
  type SubjectCard,
  type SubjectSaveRequest,
  type SubjectStats,
} from '@/api/modules/subjects'

/**
 * 学科管理（需求 §4.3.1 / 04 §5.3 A-S01~A-S11）：
 * 统计卡 4 + 学科卡片网格（色带/图标/统计/阶段列表/行内增改阶段）+ 预置色板。
 * 删除为阻断式（03 §6）：存在阶段/题目/课程/路线关联时提示并由后端 30007 阻止；
 * 阶段删除提示关联题目数，有题目时同样阻断。
 */
const loading = ref(false)
const stats = ref<SubjectStats | null>(null)
const cards = ref<SubjectCard[]>([])

const statCards = [
  { key: 'subjectCount', label: '总学科数', icon: '🎓', color: '#667eea' },
  { key: 'subjectWithStageCount', label: '有阶段的学科', icon: '📂', color: '#43e97b' },
  { key: 'stageCount', label: '阶段总数', icon: '📁', color: '#f093fb' },
  { key: 'questionCount', label: '题目总数', icon: '📝', color: '#fa709a' },
] as const

/** 预置色板（需求 4.3.1「主题颜色（预置色板）」，与原型一致） */
const THEME_COLORS = [
  '#667eea', '#4facfe', '#43e97b', '#fa709a',
  '#a18cd1', '#ff758c', '#20c997', '#f093fb',
  '#f5576c', '#ff9a9e',
]

async function loadAll(): Promise<void> {
  loading.value = true
  try {
    const [statData, cardData] = await Promise.all([getSubjectStats(), getSubjectCards()])
    stats.value = statData
    cards.value = cardData
  } finally {
    loading.value = false
  }
}

function statValue(key: keyof SubjectStats): string {
  return stats.value ? String(stats.value[key]) : '--'
}

/** 颜色工具：色带渐变与图标底色 */
function darken(hex: string, amount: number): string {
  const raw = hex.replace('#', '')
  const num = parseInt(raw, 16)
  const r = Math.max(0, Math.min(255, (num >> 16) + amount))
  const g = Math.max(0, Math.min(255, ((num >> 8) & 0xff) + amount))
  const b = Math.max(0, Math.min(255, (num & 0xff) + amount))
  return `#${((r << 16) | (g << 8) | b).toString(16).padStart(6, '0')}`
}

function hexToRgba(hex: string, alpha: number): string {
  const raw = hex.replace('#', '')
  const num = parseInt(raw, 16)
  return `rgba(${num >> 16}, ${(num >> 8) & 0xff}, ${num & 0xff}, ${alpha})`
}

// ---------- 学科新增 / 编辑 ----------
const subjectVisible = ref(false)
const subjectSaving = ref(false)
const editingSubjectId = ref<number | null>(null)
const subjectFormRef = ref<FormInstance>()
const subjectForm = reactive({ name: '', icon: '', description: '', sortOrder: null as number | null, themeColor: THEME_COLORS[0] })

const subjectRules: FormRules = {
  name: [
    { required: true, message: '请输入学科名称', trigger: 'blur' },
    { max: 50, message: '学科名称长度不能超过 50', trigger: 'blur' },
  ],
  icon: [
    { required: true, message: '请输入学科图标', trigger: 'blur' },
    { max: 50, message: '学科图标长度不能超过 50', trigger: 'blur' },
  ],
  description: [
    { required: true, message: '请输入学科描述', trigger: 'blur' },
    { max: 255, message: '学科描述长度不能超过 255', trigger: 'blur' },
  ],
  themeColor: [{ required: true, message: '请选择主题颜色', trigger: 'change' }],
}

function openCreateSubject(): void {
  editingSubjectId.value = null
  subjectForm.name = ''
  subjectForm.icon = ''
  subjectForm.description = ''
  subjectForm.sortOrder = cards.value.length + 1
  subjectForm.themeColor = THEME_COLORS[0]
  subjectVisible.value = true
}

function openEditSubject(card: SubjectCard): void {
  editingSubjectId.value = card.id
  subjectForm.name = card.name
  subjectForm.icon = card.icon
  subjectForm.description = card.description
  subjectForm.sortOrder = card.sortOrder
  subjectForm.themeColor = card.themeColor
  subjectVisible.value = true
}

async function submitSubject(): Promise<void> {
  const valid = await subjectFormRef.value?.validate().catch(() => false)
  if (!valid) return
  const payload: SubjectSaveRequest = {
    name: subjectForm.name.trim(),
    icon: subjectForm.icon.trim(),
    description: subjectForm.description.trim(),
    sortOrder: subjectForm.sortOrder,
    themeColor: subjectForm.themeColor,
  }
  subjectSaving.value = true
  try {
    if (editingSubjectId.value === null) {
      await createSubject(payload)
      ElMessage.success('学科新增成功')
    } else {
      await updateSubject(editingSubjectId.value, payload)
      ElMessage.success('学科修改成功')
    }
    subjectVisible.value = false
    await loadAll()
  } finally {
    subjectSaving.value = false
  }
}

// ---------- 学科排序 / 删除 ----------
async function handleSubjectSort(card: SubjectCard, move: 'up' | 'down'): Promise<void> {
  await sortSubject({ id: card.id, move })
  await loadAll()
}

async function handleDeleteSubject(card: SubjectCard): Promise<void> {
  // 删除提示三种情形（需求 §4.3.1）+ 课程/路线数；有关联时阻断（03 §6，后端 30007 兜底）
  const stageCount = card.stages.length
  const parts: string[] = []
  if (stageCount > 0) parts.push(`${stageCount} 个阶段`)
  if (card.questionCount > 0) parts.push(`${card.questionCount} 道题目`)
  if (card.courseCount > 0) parts.push(`${card.courseCount} 门关联课程`)
  if (card.routeCount > 0) parts.push(`${card.routeCount} 条学习路线`)
  if (parts.length > 0) {
    await ElMessageBox.alert(
      `学科「${card.name}」下仍有 ${parts.join('、')}，删除将被阻止。请先处理关联内容后再删除。`,
      '无法删除',
      { confirmButtonText: '知道了', type: 'warning' },
    )
    return
  }
  await ElMessageBox.confirm(`确定要删除学科「${card.name}」吗？此操作不可恢复。`, '提示', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'error',
  })
  await deleteSubject(card.id)
  ElMessage.success('删除成功')
  await loadAll()
}

// ---------- 阶段行内新增 / 编辑 ----------
interface InlineStageForm {
  mode: 'add' | 'edit'
  subjectId: number
  stageId: number | null
  icon: string
  name: string
  sortOrder: number | null
}

const inlineForm = ref<InlineStageForm | null>(null)

function openAddStage(card: SubjectCard): void {
  const maxSort = card.stages.reduce((max, s) => Math.max(max, s.sortOrder ?? 0), 0)
  inlineForm.value = {
    mode: 'add',
    subjectId: card.id,
    stageId: null,
    icon: '',
    name: '',
    sortOrder: card.stages.length ? maxSort + 1 : 1,
  }
}

function openEditStage(card: SubjectCard, stage: StageItem): void {
  inlineForm.value = {
    mode: 'edit',
    subjectId: card.id,
    stageId: stage.id,
    icon: stage.icon ?? '',
    name: stage.name,
    sortOrder: stage.sortOrder,
  }
}

function cancelInline(): void {
  inlineForm.value = null
}

async function submitInline(): Promise<void> {
  const form = inlineForm.value
  if (!form) return
  const name = form.name.trim()
  if (!name) {
    ElMessage.error('请输入阶段名称')
    return
  }
  const payload = {
    name,
    icon: form.icon.trim() || null,
    sortOrder: form.sortOrder,
  }
  if (form.mode === 'add') {
    await createStage(form.subjectId, payload)
    ElMessage.success('阶段添加成功')
  } else if (form.stageId !== null) {
    await updateStage(form.subjectId, form.stageId, payload)
    ElMessage.success('阶段修改成功')
  }
  inlineForm.value = null
  await loadAll()
}

// ---------- 阶段排序 / 启停 / 删除 ----------
async function handleStageSort(subjectId: number, move: 'up' | 'down', id: number): Promise<void> {
  const request: SortRequest = { id, move }
  await sortStage(subjectId, request)
  await loadAll()
}

async function handleToggleStage(card: SubjectCard, stage: StageItem): Promise<void> {
  const enable = stage.status !== 1
  await updateStageStatus(card.id, stage.id, enable ? 1 : 0)
  ElMessage.success(`阶段已${enable ? '启用' : '停用'}`)
  await loadAll()
}

async function handleDeleteStage(card: SubjectCard, stage: StageItem): Promise<void> {
  if (stage.questionCount > 0) {
    await ElMessageBox.alert(
      `阶段「${stage.name}」下仍有 ${stage.questionCount} 道关联题目，删除将被阻止。请先处理关联题目后再删除。`,
      '无法删除',
      { confirmButtonText: '知道了', type: 'warning' },
    )
    return
  }
  await ElMessageBox.confirm(`确定要删除阶段「${stage.name}」吗？此操作不可恢复。`, '提示', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'error',
  })
  await deleteStage(card.id, stage.id)
  ElMessage.success('删除成功')
  await loadAll()
}

onMounted(loadAll)
</script>

<template>
  <div class="page">
    <!-- 统计卡 4（A-S01） -->
    <div class="stat-grid">
      <div v-for="item in statCards" :key="item.key" class="stat-card">
        <div class="stat-icon" :style="{ background: hexToRgba(item.color, 0.12) }">{{ item.icon }}</div>
        <div class="stat-info">
          <div class="stat-value">{{ statValue(item.key) }}</div>
          <div class="stat-label">{{ item.label }}</div>
        </div>
      </div>
    </div>

    <!-- 学科卡片网格 -->
    <div v-loading="loading" class="subjects-grid">
      <div v-for="(card, index) in cards" :key="card.id" class="subject-card">
        <div
          class="card-accent"
          :style="{ background: `linear-gradient(135deg, ${card.themeColor}, ${darken(card.themeColor, -20)})` }"
        />
        <div class="card-header">
          <div class="card-info">
            <div class="subject-icon" :style="{ background: hexToRgba(card.themeColor, 0.12) }">{{ card.icon }}</div>
            <div class="subject-meta">
              <div class="subject-name">
                {{ card.name }}
                <span class="sort-badge" title="排序号">第{{ index + 1 }}位</span>
              </div>
              <div class="subject-desc">{{ card.description }}</div>
            </div>
          </div>
          <div class="card-actions">
            <el-button v-permission="'subject:edit'" class="icon-btn" title="上移" :disabled="index === 0" @click="handleSubjectSort(card, 'up')">
              <el-icon><Top /></el-icon>
            </el-button>
            <el-button v-permission="'subject:edit'" class="icon-btn" title="下移" :disabled="index === cards.length - 1" @click="handleSubjectSort(card, 'down')">
              <el-icon><Bottom /></el-icon>
            </el-button>
            <el-button v-permission="'subject:edit'" class="icon-btn" title="编辑学科" @click="openEditSubject(card)">
              <el-icon><EditPen /></el-icon>
            </el-button>
            <el-button v-permission="'subject:delete'" class="icon-btn danger" title="删除学科" @click="handleDeleteSubject(card)">
              <el-icon><Delete /></el-icon>
            </el-button>
          </div>
        </div>

        <div class="card-stats">
          <div class="card-stat">🎬 课程 <b>{{ card.courseCount }}</b></div>
          <div class="card-stat">🗺️ 路线 <b>{{ card.routeCount }}</b></div>
          <div class="card-stat">📝 题目 <b>{{ card.questionCount }}</b></div>
        </div>

        <div class="card-body">
          <div class="stage-title">
            <span>阶段</span>
            <span class="count">{{ card.stages.length }}</span>
          </div>

          <div v-if="!card.stages.length && inlineForm?.subjectId !== card.id" class="stage-empty">
            暂无阶段，点击下方按钮添加
          </div>

          <div class="stage-list">
            <!-- 行内新增/编辑表单 -->
            <div v-if="inlineForm && inlineForm.subjectId === card.id" class="stage-item inline-form">
              <input v-model="inlineForm.icon" class="inline-icon" placeholder="图标" maxlength="50" />
              <input
                v-model="inlineForm.name"
                class="inline-name"
                placeholder="阶段名称"
                maxlength="50"
                @keyup.enter="submitInline"
              />
              <input
                v-model.number="inlineForm.sortOrder"
                class="inline-sort"
                type="number"
                min="0"
                max="9999"
                title="排序号"
              />
              <div class="inline-actions">
                <el-button size="small" type="primary" @click="submitInline"><el-icon><Check /></el-icon>确定</el-button>
                <el-button size="small" @click="cancelInline"><el-icon><Close /></el-icon>取消</el-button>
              </div>
            </div>

            <div v-for="stage in card.stages" :key="stage.id" class="stage-item">
              <span class="stage-icon">{{ stage.icon || '📁' }}</span>
              <div class="stage-info">
                <div class="stage-name">
                  {{ stage.name }}
                  <span class="sort-badge-sm" title="排序号">{{ stage.sortOrder }}</span>
                </div>
                <div class="stage-count">{{ stage.questionCount }} 道题目</div>
              </div>
              <div class="stage-actions">
                <el-button
                  v-permission="'subject:edit'"
                  class="sm-btn"
                  title="上移"
                  :disabled="card.stages.indexOf(stage) === 0"
                  @click="handleStageSort(card.id, 'up', stage.id)"
                >
                  <el-icon><Top /></el-icon>
                </el-button>
                <el-button
                  v-permission="'subject:edit'"
                  class="sm-btn"
                  title="下移"
                  :disabled="card.stages.indexOf(stage) === card.stages.length - 1"
                  @click="handleStageSort(card.id, 'down', stage.id)"
                >
                  <el-icon><Bottom /></el-icon>
                </el-button>
                <el-switch
                  v-permission="'subject:edit'"
                  class="stage-switch"
                  :model-value="stage.status === 1"
                  size="small"
                  title="启用/停用"
                  @change="handleToggleStage(card, stage)"
                />
                <el-button v-permission="'subject:edit'" class="sm-btn" title="编辑" @click="openEditStage(card, stage)">
                  <el-icon><EditPen /></el-icon>
                </el-button>
                <el-button v-permission="'subject:delete'" class="sm-btn danger" title="删除" @click="handleDeleteStage(card, stage)">
                  <el-icon><Delete /></el-icon>
                </el-button>
              </div>
            </div>
          </div>

          <el-button v-permission="'subject:add'" class="add-stage-btn" @click="openAddStage(card)">
            <el-icon><Plus /></el-icon>添加阶段
          </el-button>
        </div>
      </div>

      <!-- 新增学科入口卡片 -->
      <button v-permission="'subject:add'" type="button" class="add-subject-card" @click="openCreateSubject">
        <span class="plus-icon">＋</span>
        <span class="add-label">新增学科</span>
        <span class="add-hint">点击创建新学科</span>
      </button>
    </div>

    <!-- 新增 / 编辑学科弹窗 -->
    <el-dialog
      v-model="subjectVisible"
      :title="editingSubjectId === null ? '新增学科' : '编辑学科'"
      width="480px"
      destroy-on-close
    >
      <el-form ref="subjectFormRef" :model="subjectForm" :rules="subjectRules" label-width="90px">
        <el-form-item label="学科名称" prop="name">
          <el-input v-model="subjectForm.name" placeholder="请输入学科名称" maxlength="50" />
        </el-form-item>
        <el-form-item label="学科图标" prop="icon">
          <el-input v-model="subjectForm.icon" placeholder="例如：🤖、🧠、🎨" maxlength="50" />
          <div class="form-tip">请输入一个 Emoji 作为学科图标</div>
        </el-form-item>
        <el-form-item label="学科描述" prop="description">
          <el-input v-model="subjectForm.description" type="textarea" :rows="3" placeholder="请输入学科描述" maxlength="255" show-word-limit />
        </el-form-item>
        <el-form-item label="排序号" prop="sortOrder">
          <el-input-number v-model="subjectForm.sortOrder" :min="0" :max="9999" />
          <div class="form-tip">数字越小排序越靠前</div>
        </el-form-item>
        <el-form-item label="主题颜色" prop="themeColor">
          <div class="color-options">
            <button
              v-for="color in THEME_COLORS"
              :key="color"
              type="button"
              class="color-option"
              :class="{ selected: subjectForm.themeColor === color }"
              :style="{ background: color }"
              @click="subjectForm.themeColor = color"
            />
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="subjectVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button type="primary" :loading="subjectSaving" @click="submitSubject">
          <el-icon><Check /></el-icon>{{ editingSubjectId === null ? '确认新增' : '保存修改' }}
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
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 16px;
}
.stat-card {
  display: flex;
  align-items: center;
  gap: 14px;
  background: #fff;
  border-radius: 12px;
  padding: 18px 20px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
}
.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  flex-shrink: 0;
}
.stat-value {
  font-size: 22px;
  font-weight: 700;
}
.stat-label {
  font-size: 13px;
  color: var(--text-secondary);
  margin-top: 2px;
}

/* ---------- 学科卡片网格 ---------- */
.subjects-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(380px, 1fr));
  gap: 20px;
}
.subject-card {
  background: #fff;
  border-radius: 14px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.06);
  overflow: hidden;
  display: flex;
  flex-direction: column;
  transition: box-shadow 0.25s, transform 0.25s;
}
.subject-card:hover {
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.1);
  transform: translateY(-2px);
}
.card-accent {
  height: 6px;
  width: 100%;
}
.card-header {
  padding: 18px 22px 0 22px;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
}
.card-info {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.subject-icon {
  width: 50px;
  height: 50px;
  border-radius: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 25px;
  flex-shrink: 0;
}
.subject-meta {
  min-width: 0;
}
.subject-name {
  font-size: 17px;
  font-weight: 700;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  row-gap: 2px;
}
.subject-desc {
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.5;
  margin-top: 4px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.sort-badge {
  font-size: 11px;
  font-weight: 500;
  color: var(--text-secondary);
  background: #f4f4f5;
  padding: 1px 6px;
  border-radius: 4px;
  margin-left: 8px;
  white-space: nowrap;
  flex-shrink: 0;
}
.sort-badge-sm {
  font-size: 10px;
  font-weight: 500;
  color: var(--text-secondary);
  background: #f4f4f5;
  padding: 0 4px;
  border-radius: 3px;
  margin-left: 4px;
}
.card-actions {
  display: flex;
  gap: 4px;
  flex-shrink: 0;
}
.icon-btn {
  width: 30px;
  height: 30px;
  padding: 0;
  border: none;
  background: #f5f7fa;
  border-radius: 8px;
  color: var(--text-secondary);
}
.icon-btn:hover {
  background: #e8eaed;
  color: #303133;
}
.icon-btn.danger:hover {
  background: rgba(245, 108, 108, 0.1);
  color: #f56c6c;
}

/* ---------- 卡片统计 ---------- */
.card-stats {
  display: flex;
  gap: 22px;
  padding: 14px 22px;
}
.card-stat {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 13px;
  color: var(--text-secondary);
}
.card-stat b {
  color: #606266;
}

/* ---------- 阶段列表 ---------- */
.card-body {
  padding: 0 22px 18px 22px;
  flex: 1;
  display: flex;
  flex-direction: column;
}
.stage-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
  padding: 10px 0 8px 0;
  border-top: 1px solid #f0f2f5;
  display: flex;
  align-items: center;
  gap: 8px;
}
.stage-title .count {
  background: #f0f2f5;
  padding: 1px 8px;
  border-radius: 10px;
  font-size: 12px;
}
.stage-empty {
  text-align: center;
  padding: 16px 0 4px;
  color: #c0c4cc;
  font-size: 13px;
}
.stage-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.stage-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 12px;
  background: #f8f9fb;
  border-radius: 10px;
}
.stage-icon {
  font-size: 17px;
  flex-shrink: 0;
}
.stage-info {
  flex: 1;
  min-width: 0;
}
.stage-name {
  font-size: 14px;
  font-weight: 500;
}
.stage-count {
  font-size: 12px;
  color: var(--text-secondary);
}
.stage-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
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
  background: #e8eaed;
  color: #303133;
}
.sm-btn.danger:hover {
  background: rgba(245, 108, 108, 0.1);
  color: #f56c6c;
}
.stage-switch {
  --el-switch-on-color: #67c23a;
}

/* 行内新增/编辑表单 */
.inline-form {
  background: #ecf5ff;
  flex-wrap: wrap;
}
.inline-icon {
  width: 44px;
  min-width: 0;
  height: 30px;
  text-align: center;
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  font-size: 15px;
  outline: none;
}
.inline-name {
  flex: 1;
  min-width: 0;
  height: 30px;
  padding: 0 10px;
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  font-size: 13px;
  outline: none;
}
.inline-sort {
  width: 56px;
  min-width: 0;
  height: 30px;
  text-align: center;
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  font-size: 12px;
  outline: none;
}
.inline-actions {
  display: flex;
  gap: 6px;
  flex-shrink: 0;
  margin-left: auto;
}
.inline-actions .el-button {
  margin-left: 0;
  padding: 5px 10px;
}

/* 添加阶段按钮 */
.add-stage-btn {
  width: 100%;
  margin-top: 10px;
  border: 1.5px dashed #dcdfe6;
  border-radius: 10px;
  color: var(--text-secondary);
  background: transparent;
}
.add-stage-btn:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
  background: rgba(64, 158, 255, 0.04);
}

/* ---------- 新增学科入口 ---------- */
.add-subject-card {
  min-height: 220px;
  border: 2px dashed #dcdfe6;
  border-radius: 14px;
  background: transparent;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  cursor: pointer;
  color: #909399;
  font-family: inherit;
  transition: all 0.25s ease;
}
.add-subject-card:hover {
  border-color: var(--color-primary);
  color: var(--color-primary);
  background: rgba(64, 158, 255, 0.04);
}
.add-subject-card .plus-icon {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  background: #f5f7fa;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  transition: all 0.25s ease;
}
.add-subject-card:hover .plus-icon {
  background: rgba(64, 158, 255, 0.12);
}
.add-subject-card .add-label {
  font-size: 15px;
  font-weight: 600;
}
.add-subject-card .add-hint {
  font-size: 12px;
  color: #c0c4cc;
}

/* ---------- 色板 ---------- */
.color-options {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.color-option {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  border: 2.5px solid transparent;
  cursor: pointer;
  transition: all 0.2s;
  padding: 0;
}
.color-option:hover {
  transform: scale(1.1);
}
.color-option.selected {
  border-color: #303133;
  transform: scale(1.15);
}
.form-tip {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.6;
}

@media (max-width: 860px) {
  .subjects-grid {
    grid-template-columns: 1fr;
  }
}
</style>
