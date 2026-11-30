<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  clearLogs,
  exportLogs,
  getLogDetail,
  getLogList,
  OPERATION_TYPE_OPTIONS,
  type LogRow,
} from '@/api/modules/logs'
import { formatDateTimeFull } from '@/utils/format'

/**
 * 操作日志（04 §5.11 A-G01~A-G04）：
 * 筛选标签为需求 4.5.3 的 7 组中文标签（附录 C）；导出走 blob + RFC 5987 文件名；
 * 清空为物理删除且自身留痕（X7），需二次确认。
 */
const loading = ref(false)

/** 操作类型 → 标签色（辅助展示，无业务语义） */
function actionTagType(action: string): 'success' | 'primary' | 'warning' | 'danger' | 'info' {
  if (action === '登录') return 'success'
  if (action === '新增') return 'primary'
  if (action === '修改') return 'warning'
  if (action === '删除') return 'danger'
  return 'info'
}
const rows = ref<LogRow[]>([])
const total = ref(0)
const filters = reactive({
  keyword: '',
  operationType: '全部',
  dateRange: null as [string, string] | null,
  startDate: '',
  endDate: '',
})
const paging = reactive({ page: 1, pageSize: 10 })

async function loadList(): Promise<void> {
  loading.value = true
  try {
    const data = await getLogList({
      keyword: filters.keyword.trim() || undefined,
      operationType: filters.operationType === '全部' ? undefined : filters.operationType,
      startDate: filters.startDate || undefined,
      endDate: filters.endDate || undefined,
      page: paging.page,
      pageSize: paging.pageSize,
    })
    rows.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function handleDateRangeChange(range: [string, string] | null): void {
  if (range && range.length === 2) {
    filters.startDate = range[0]
    filters.endDate = range[1]
  } else {
    filters.startDate = ''
    filters.endDate = ''
  }
  handlePageChange(1)
}

function handlePageChange(page: number): void {
  paging.page = page
  loadList()
}

function handleSizeChange(size: number): void {
  paging.pageSize = size
  paging.page = 1
  loadList()
}

function resetFilters(): void {
  filters.keyword = ''
  filters.operationType = '全部'
  filters.dateRange = null
  filters.startDate = ''
  filters.endDate = ''
  paging.page = 1
  loadList()
}

// ---------- 详情 ----------
const detailVisible = ref(false)
const detail = ref<LogRow | null>(null)

async function openDetail(row: LogRow): Promise<void> {
  detail.value = await getLogDetail(row.id)
  detailVisible.value = true
}

// ---------- 导出 / 清空 ----------
const exporting = ref(false)

async function handleExport(): Promise<void> {
  exporting.value = true
  try {
    await exportLogs({
      keyword: filters.keyword.trim() || undefined,
      operationType: filters.operationType === '全部' ? undefined : filters.operationType,
      startDate: filters.startDate || undefined,
      endDate: filters.endDate || undefined,
    })
    ElMessage.success('日志导出成功')
  } finally {
    exporting.value = false
  }
}

async function handleClear(): Promise<void> {
  await ElMessageBox.confirm(
    '清空后日志不可恢复（清空动作本身会留痕），确定要清空全部操作日志吗？',
    '警告',
    { confirmButtonText: '清空', cancelButtonText: '取消', type: 'error' },
  )
  await clearLogs()
  ElMessage.success('日志已清空')
  paging.page = 1
  await loadList()
}

onMounted(loadList)
</script>

<template>
  <div class="page">
    <!-- 筛选栏 -->
    <el-card shadow="never" class="filter-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          placeholder="搜索用户/操作/目标..."
          clearable
          class="filter-keyword"
          @keyup.enter="handlePageChange(1)"
          @clear="handlePageChange(1)"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="filters.operationType" class="filter-select" @change="handlePageChange(1)">
          <el-option v-for="label in OPERATION_TYPE_OPTIONS" :key="label" :label="label" :value="label" />
        </el-select>
        <el-date-picker
          v-model="filters.dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          class="filter-date"
          @change="handleDateRangeChange"
        />
        <el-button type="primary" @click="handlePageChange(1)">
          <el-icon><Search /></el-icon>查询
        </el-button>
        <el-button @click="resetFilters"><el-icon><RefreshLeft /></el-icon>重置</el-button>
        <div class="filter-actions">
          <el-button :loading="exporting" @click="handleExport">
            <el-icon><Download /></el-icon>导出日志
          </el-button>
          <el-button type="danger" plain @click="handleClear">
            <el-icon><Delete /></el-icon>清空日志
          </el-button>
        </div>
      </div>
    </el-card>

    <!-- 日志表格 -->
    <el-card shadow="never">
      <el-table v-loading="loading" :data="rows" empty-text="暂无匹配的日志记录">
        <el-table-column prop="id" label="日志ID" width="90" />
        <el-table-column label="用户" min-width="130">
          <template #default="{ row }">
            <div class="user-cell">
              <span class="user-avatar">{{ row.username.charAt(0).toUpperCase() }}</span>
              <span>{{ row.username }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110">
          <template #default="{ row }">
            <el-tag :type="actionTagType(row.action)" effect="light">{{ row.action }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="目标" min-width="180">
          <template #default="{ row }">
            <span class="target-text">{{ row.targetType }}「{{ row.targetName }}」</span>
          </template>
        </el-table-column>
        <el-table-column prop="ip" label="IP地址" width="160" />
        <el-table-column label="时间" width="180">
          <template #default="{ row }">{{ formatDateTimeFull(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)"><el-icon><View /></el-icon>详情</el-button>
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
        :page-sizes="[10, 20, 50, 100]"
        @current-change="handlePageChange"
        @size-change="handleSizeChange"
      />
    </el-card>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailVisible" title="日志详情" width="520px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="日志ID">{{ detail.id }}</el-descriptions-item>
        <el-descriptions-item label="操作用户">{{ detail.username }}</el-descriptions-item>
        <el-descriptions-item label="操作类型">{{ detail.action }}</el-descriptions-item>
        <el-descriptions-item label="对象类型">{{ detail.targetType }}</el-descriptions-item>
        <el-descriptions-item label="操作对象">{{ detail.targetName }}</el-descriptions-item>
        <el-descriptions-item label="IP地址">{{ detail.ip }}</el-descriptions-item>
        <el-descriptions-item label="操作时间">{{ formatDateTimeFull(detail.createdAt) }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button type="primary" @click="detailVisible = false"><el-icon><Close /></el-icon>关闭</el-button>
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
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}
.filter-keyword {
  width: 220px;
}
.filter-select {
  width: 160px;
}
.filter-date {
  width: 260px;
}
.filter-actions {
  margin-left: auto;
  display: flex;
  gap: 12px;
}
.user-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.user-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: linear-gradient(135deg, #667eea, #764ba2);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
  flex-shrink: 0;
}
.target-text {
  color: var(--text-secondary);
  font-size: 13px;
}
.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
