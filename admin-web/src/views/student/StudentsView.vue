<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  batchDeleteStudents,
  batchStudentStatus,
  changeStudentStatus,
  deleteStudent,
  difficultyLabel,
  exportStudents,
  genderLabel,
  getStudentDetail,
  getStudentInterviews,
  getStudentList,
  statusLabel,
  STATUS_OPTIONS,
  type InterviewRecord,
  type StudentDetail,
  type StudentRow,
} from '@/api/modules/students'
import { formatDateTime, formatDateTimeFull } from '@/utils/format'

/**
 * 学员管理（04 §5.8 A-U01~A-U08）：列表/启禁用/删除/详情学习统计/面试记录/导出。
 * 手机号完整展示不脱敏（注 1）；统计由后端按当前页批量聚合（注 2）。
 */

// ---------- 列表 ----------
const loading = ref(false)
const rows = ref<StudentRow[]>([])
const total = ref(0)
const paging = reactive({ page: 1, pageSize: 10 })
const selectedIds = ref<number[]>([])

const filters = reactive({
  keyword: '',
  status: undefined as number | undefined,
})

async function loadAll(): Promise<void> {
  loading.value = true
  try {
    const pageData = await getStudentList({
      keyword: filters.keyword.trim() || undefined,
      status: filters.status,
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
  filters.status = undefined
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

function handleSelectionChange(selection: StudentRow[]): void {
  selectedIds.value = selection.map((row) => row.id)
}

function clearSelection(): void {
  // 清空表格勾选：重载当前页触发 selection-change 归零
  loadAll()
}

// ---------- 头像（首字母 + 渐变色，原型取色板） ----------
const avatarColors = [
  'linear-gradient(135deg, #667eea, #764ba2)',
  'linear-gradient(135deg, #43e97b, #38f9d7)',
  'linear-gradient(135deg, #fa709a, #fee140)',
  'linear-gradient(135deg, #4facfe, #00f2fe)',
  'linear-gradient(135deg, #f093fb, #f5576c)',
  'linear-gradient(135deg, #4bc0c8, #c779d0)',
]

function avatarStyle(id: number): string {
  return `background:${avatarColors[id % avatarColors.length]}`
}

function firstChar(name: string): string {
  return name ? name.charAt(0) : '?'
}

// ---------- 启用 / 禁用 ----------
async function toggleStatus(row: StudentRow): Promise<void> {
  const target = row.status === 1 ? 0 : 1
  const label = target === 1 ? '启用' : '禁用'
  await ElMessageBox.confirm(`确认${label}学员「${row.nickname}」吗？`, '提示', {
    confirmButtonText: label,
    cancelButtonText: '取消',
    type: 'warning',
  })
  await changeStudentStatus(row.id, target)
  ElMessage.success(`学员已${label}`)
  loadAll()
}

async function handleBatchStatus(status: number): Promise<void> {
  const label = status === 1 ? '启用' : '禁用'
  await ElMessageBox.confirm(
    `确认${label}已选中的 ${selectedIds.value.length} 个学员吗？`,
    '提示',
    { confirmButtonText: label, cancelButtonText: '取消', type: 'warning' },
  )
  await batchStudentStatus(selectedIds.value, status)
  ElMessage.success(`已${label} ${selectedIds.value.length} 个学员`)
  loadAll()
}

// ---------- 删除 ----------
async function handleDelete(row: StudentRow): Promise<void> {
  await ElMessageBox.confirm(
    `确认删除学员「${row.nickname}」吗？此操作不可恢复！`,
    '删除确认',
    { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
  )
  await deleteStudent(row.id)
  ElMessage.success('学员已删除')
  loadAll()
}

async function handleBatchDelete(): Promise<void> {
  await ElMessageBox.confirm(
    `确认删除已选中的 ${selectedIds.value.length} 个学员吗？此操作不可恢复！`,
    '批量删除确认',
    { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
  )
  await batchDeleteStudents(selectedIds.value)
  ElMessage.success(`已删除 ${selectedIds.value.length} 个学员`)
  loadAll()
}

// ---------- 导出 ----------
async function handleExport(): Promise<void> {
  await exportStudents({
    keyword: filters.keyword.trim() || undefined,
    status: filters.status,
  })
  ElMessage.success('导出成功')
}

// ---------- 详情 + 面试记录 ----------
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<StudentDetail | null>(null)
const interviews = ref<InterviewRecord[]>([])
const interviewTotal = ref(0)
const interviewPaging = reactive({ page: 1, pageSize: 5 })
const currentDetailId = ref(0)

async function openDetail(row: StudentRow): Promise<void> {
  currentDetailId.value = row.id
  detail.value = null
  interviews.value = []
  interviewTotal.value = 0
  interviewPaging.page = 1
  detailVisible.value = true
  await loadDetail()
}

async function loadDetail(): Promise<void> {
  detailLoading.value = true
  try {
    const [detailData, interviewPage] = await Promise.all([
      getStudentDetail(currentDetailId.value),
      getStudentInterviews(currentDetailId.value, interviewPaging.page, interviewPaging.pageSize),
    ])
    detail.value = detailData
    interviews.value = interviewPage.list
    interviewTotal.value = interviewPage.total
  } finally {
    detailLoading.value = false
  }
}

async function handleInterviewPage(page: number): Promise<void> {
  interviewPaging.page = page
  const interviewPage = await getStudentInterviews(
    currentDetailId.value,
    interviewPaging.page,
    interviewPaging.pageSize,
  )
  interviews.value = interviewPage.list
  interviewTotal.value = interviewPage.total
}

onMounted(() => {
  loadAll()
})
</script>

<template>
  <div class="page">
    <!-- 筛选 + 批量/导出 -->
    <el-card shadow="never" class="filter-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          placeholder="搜索昵称/手机号..."
          clearable
          class="filter-keyword"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select
          v-model="filters.status"
          placeholder="全部状态"
          clearable
          class="filter-select"
          @change="handleSearch"
        >
          <el-option v-for="o in STATUS_OPTIONS" :key="o.value" :label="o.label" :value="o.value" />
        </el-select>
        <el-button type="primary" @click="handleSearch"><el-icon><Search /></el-icon>查询</el-button>
        <el-button @click="resetFilters"><el-icon><RefreshLeft /></el-icon>重置</el-button>
        <div class="filter-actions">
          <el-button v-permission="'student:edit'" :disabled="!selectedIds.length" @click="handleBatchStatus(1)">
            <el-icon><Top /></el-icon>批量启用
          </el-button>
          <el-button v-permission="'student:edit'" :disabled="!selectedIds.length" @click="handleBatchStatus(0)">
            <el-icon><Bottom /></el-icon>批量禁用
          </el-button>
          <el-button
            v-permission="'student:delete'"
            type="danger"
            plain
            :disabled="!selectedIds.length"
            @click="handleBatchDelete"
          >
            <el-icon><Delete /></el-icon>批量删除
          </el-button>
          <el-button v-permission="'student:view'" @click="handleExport">
            <el-icon><Download /></el-icon>导出
          </el-button>
        </div>
      </div>
    </el-card>

    <!-- 列表 -->
    <el-card shadow="never">
      <div v-if="selectedIds.length" class="batch-bar">
        <span class="batch-info">已选择 <b>{{ selectedIds.length }}</b> 项</span>
        <el-button link type="primary" @click="clearSelection">取消选择</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" empty-text="没有找到匹配的学员" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="48" />
        <el-table-column label="学员" min-width="200">
          <template #default="{ row }">
            <div class="user-cell" @click="openDetail(row)">
              <div class="user-avatar" :style="avatarStyle(row.id)">{{ firstChar(row.nickname) }}</div>
              <span class="user-nickname">{{ row.nickname }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="手机号" width="130">
          <template #default="{ row }">{{ row.mobile }}</template>
        </el-table-column>
        <el-table-column label="注册时间" width="160">
          <template #default="{ row }">
            <span class="muted-text">{{ formatDateTime(row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="学习天数" width="100" align="center">
          <template #default="{ row }">{{ row.studyDays }}天</template>
        </el-table-column>
        <el-table-column label="刷题/面试" width="130" align="center">
          <template #default="{ row }">{{ row.practiceCount }}题 / {{ row.interviewCount }}次</template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <div class="action-buttons">
              <el-button link type="info" @click="openDetail(row)">
                <el-icon><View /></el-icon>查看详情
              </el-button>
              <el-button
                v-permission="'student:edit'"
                :link="true"
                :type="row.status === 1 ? 'danger' : 'success'"
                @click="toggleStatus(row)"
              >
                <el-icon><Bottom v-if="row.status === 1" /><Top v-else /></el-icon>
                {{ row.status === 1 ? '禁用' : '启用' }}
              </el-button>
              <el-button v-permission="'student:delete'" link type="danger" @click="handleDelete(row)">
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

    <!-- 学员详情弹窗（资料 + 学习统计 + 面试记录明细） -->
    <el-dialog v-model="detailVisible" title="学员详情" width="880px" destroy-on-close>
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <div class="detail-grid">
            <!-- 左：资料 -->
            <div class="detail-profile">
              <div class="profile-avatar" :style="avatarStyle(detail.id)">{{ firstChar(detail.nickname) }}</div>
              <h3>{{ detail.nickname }}</h3>
              <el-tag :type="detail.status === 1 ? 'success' : 'danger'" size="small">
                {{ statusLabel(detail.status) }}
              </el-tag>
              <ul class="profile-info">
                <li><span class="label">手机号</span><span class="value">{{ detail.mobile }}</span></li>
                <li><span class="label">邮箱</span><span class="value">{{ detail.email || '-' }}</span></li>
                <li><span class="label">性别</span><span class="value">{{ genderLabel(detail.gender) }}</span></li>
                <li><span class="label">注册时间</span><span class="value">{{ formatDateTime(detail.createdAt) }}</span></li>
                <li><span class="label">最后登录</span><span class="value">{{ formatDateTime(detail.lastLoginAt) }}</span></li>
              </ul>
            </div>

            <!-- 右：学习统计 + 面试累计 -->
            <div class="detail-main">
              <div class="detail-section">
                <h4>学习统计</h4>
                <div class="stats-row">
                  <div class="stat-item">
                    <div class="num blue">{{ detail.studyDays }}</div>
                    <div class="desc">学习天数</div>
                  </div>
                  <div class="stat-item">
                    <div class="num green">{{ detail.courseCount }}</div>
                    <div class="desc">已学课程</div>
                  </div>
                  <div class="stat-item">
                    <div class="num orange">{{ detail.practiceCount }}</div>
                    <div class="desc">刷题总数</div>
                  </div>
                  <div class="stat-item">
                    <div class="num purple">{{ detail.accuracyRate }}%</div>
                    <div class="desc">正确率</div>
                  </div>
                </div>
              </div>
              <div class="detail-section">
                <h4>面试记录</h4>
                <div class="interview-count-card">
                  <div class="num">{{ detail.interviewCount }}</div>
                  <div class="desc">累计面试次数</div>
                </div>
              </div>
            </div>
          </div>

          <!-- 下：面试记录明细（弹窗内分页，默认 5 条/页） -->
          <div class="detail-section interview-section">
            <h4>面试记录明细</h4>
            <el-table :data="interviews" size="small" empty-text="该学员还没有面试记录">
              <el-table-column label="面试时间" width="170">
                <template #default="{ row }">{{ formatDateTimeFull(row.completedAt) }}</template>
              </el-table-column>
              <el-table-column label="学科" min-width="140">
                <template #default="{ row }">{{ row.subjectName || '-' }}</template>
              </el-table-column>
              <el-table-column label="难度" width="80" align="center">
                <template #default="{ row }">{{ difficultyLabel(row.difficulty) }}</template>
              </el-table-column>
              <el-table-column label="题数" width="70" align="center">
                <template #default="{ row }">{{ row.questionCount }}</template>
              </el-table-column>
              <el-table-column label="综合评分" width="100" align="center">
                <template #default="{ row }">
                  {{ row.overallScore == null ? '-' : row.overallScore }}
                </template>
              </el-table-column>
            </el-table>
            <div v-if="interviewTotal > interviewPaging.pageSize" class="interview-pager">
              <span class="pager-info">共 {{ interviewTotal }} 条记录</span>
              <el-pagination
                small
                layout="prev, pager, next"
                :total="interviewTotal"
                :current-page="interviewPaging.page"
                :page-size="interviewPaging.pageSize"
                @current-change="handleInterviewPage"
              />
            </div>
          </div>
        </template>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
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
  width: 220px;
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
  color: var(--text-secondary, #909399);
  font-size: 13px;
}

/* ---------- 列表 ---------- */
.user-cell {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}
.user-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  flex-shrink: 0;
}
.user-nickname {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, #303133);
}
.muted-text {
  font-size: 13px;
  color: var(--text-secondary, #909399);
}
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

/* ---------- 详情弹窗 ---------- */
.detail-body {
  min-height: 240px;
}
.detail-grid {
  display: grid;
  grid-template-columns: 260px 1fr;
  gap: 24px;
}
.detail-profile {
  background: var(--bg-page, #f5f7fa);
  border-radius: 12px;
  padding: 24px 16px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}
.profile-avatar {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 26px;
  font-weight: 700;
}
.detail-profile h3 {
  margin: 0;
  font-size: 17px;
  color: var(--text-primary, #303133);
}
.profile-info {
  list-style: none;
  margin: 8px 0 0;
  padding: 0;
  width: 100%;
}
.profile-info li {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  padding: 7px 4px;
  font-size: 13px;
  border-bottom: 1px dashed var(--border-color, #e4e7ed);
}
.profile-info .label {
  color: var(--text-secondary, #909399);
  flex-shrink: 0;
}
.profile-info .value {
  color: var(--text-primary, #303133);
  text-align: right;
  word-break: break-all;
}

.detail-main {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.detail-section h4 {
  margin: 0 0 12px;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary, #303133);
}
.stats-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}
.stat-item {
  background: var(--bg-page, #f5f7fa);
  border-radius: 10px;
  padding: 16px 8px;
  text-align: center;
}
.stat-item .num {
  font-size: 24px;
  font-weight: 700;
}
.stat-item .num.blue { color: #409eff; }
.stat-item .num.green { color: #67c23a; }
.stat-item .num.orange { color: #e6a23c; }
.stat-item .num.purple { color: #9254de; }
.stat-item .desc {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-secondary, #909399);
}
.interview-count-card {
  background: var(--bg-page, #f5f7fa);
  border-radius: 8px;
  padding: 16px;
  text-align: center;
}
.interview-count-card .num {
  font-size: 28px;
  font-weight: 700;
  color: #409eff;
}
.interview-count-card .desc {
  margin-top: 4px;
  font-size: 13px;
  color: var(--text-secondary, #909399);
}

.interview-section {
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid var(--border-color, #e4e7ed);
}
.interview-pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 10px;
}
.pager-info {
  font-size: 13px;
  color: var(--text-secondary, #909399);
}
</style>
