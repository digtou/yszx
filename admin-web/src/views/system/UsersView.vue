<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  batchDeleteUsers,
  batchUserStatus,
  createUser,
  deleteUser,
  getRoleOptions,
  getUserDetail,
  getUserList,
  resetUserPassword,
  updateUser,
  type RoleOption,
  type UserDetailResponse,
  type UserRow,
} from '@/api/modules/users'
import { useUserStore } from '@/stores/user'
import { formatDateTime, formatDateTimeFull } from '@/utils/format'

/**
 * 用户管理（04 §5.9 A-M01~A-M09）：
 * 列表筛选 + 增改删 + 批量启禁用 + 重置密码（回显默认密码一次）+ 详情抽屉。
 * 约束提示：内置账号角色只读、不可删；不可禁用/删除自己（X6，后端兜底）。
 */
const userStore = useUserStore()

// ---------- 列表与筛选 ----------
const loading = ref(false)
const rows = ref<UserRow[]>([])
const total = ref(0)
const filters = reactive({ keyword: '', roleId: undefined as number | undefined, status: undefined as number | undefined })
const paging = reactive({ page: 1, pageSize: 10 })
const selectedIds = ref<number[]>([])

const roleOptions = ref<RoleOption[]>([])

async function loadList(): Promise<void> {
  loading.value = true
  try {
    const data = await getUserList({
      keyword: filters.keyword.trim() || undefined,
      roleId: filters.roleId,
      status: filters.status,
      page: paging.page,
      pageSize: paging.pageSize,
    })
    rows.value = data.list
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function resetFilters(): void {
  filters.keyword = ''
  filters.roleId = undefined
  filters.status = undefined
  paging.page = 1
  loadList()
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

function handleSelectionChange(selection: UserRow[]): void {
  selectedIds.value = selection.map((row) => row.id)
}

// ---------- 新增 / 编辑 ----------
const dialogVisible = ref(false)
const dialogSaving = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  username: '',
  mobile: '',
  email: '',
  roleId: undefined as number | undefined,
  password: '',
  newPassword: '',
  status: 1,
})

const MOBILE_PATTERN = /^1[3-9]\d{9}$/
const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { max: 50, message: '用户名长度不能超过 50', trigger: 'blur' },
  ],
  mobile: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: MOBILE_PATTERN, message: '手机号格式不正确', trigger: 'blur' },
  ],
  email: [{ max: 100, message: '邮箱长度不能超过 100', trigger: 'blur' }],
  roleId: [{ required: true, message: '请选择角色', trigger: 'change' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度须为 6~20 位', trigger: 'blur' },
  ],
  newPassword: [{ min: 6, max: 20, message: '新密码长度须为 6~20 位', trigger: 'blur' }],
}

/** 当前编辑目标是否内置账号（角色只读） */
const editingBuiltin = ref(false)

function openCreate(): void {
  editingId.value = null
  editingBuiltin.value = false
  form.username = ''
  form.mobile = ''
  form.email = ''
  form.roleId = roleOptions.value[0]?.id
  form.password = ''
  form.newPassword = ''
  form.status = 1
  dialogVisible.value = true
}

function openEdit(row: UserRow): void {
  editingId.value = row.id
  editingBuiltin.value = row.isBuiltin === 1
  form.username = row.username
  form.mobile = row.mobile ?? ''
  form.email = row.email ?? ''
  form.roleId = row.roleId
  form.password = ''
  form.newPassword = ''
  form.status = row.status
  dialogVisible.value = true
}

async function submitForm(): Promise<void> {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  dialogSaving.value = true
  try {
    if (editingId.value === null) {
      await createUser({
        username: form.username.trim(),
        mobile: form.mobile.trim(),
        email: form.email.trim() || null,
        roleId: form.roleId!,
        password: form.password,
        status: form.status,
      })
      ElMessage.success('新增用户成功')
    } else {
      await updateUser(editingId.value, {
        username: form.username.trim(),
        mobile: form.mobile.trim(),
        email: form.email.trim() || null,
        roleId: form.roleId!,
        newPassword: form.newPassword || null,
        status: form.status,
      })
      ElMessage.success('保存修改成功')
    }
    dialogVisible.value = false
    await loadList()
  } finally {
    dialogSaving.value = false
  }
}

// ---------- 状态 / 删除 / 重置密码 ----------
async function toggleStatus(row: UserRow): Promise<void> {
  const enable = row.status !== 1
  const target = enable ? '启用' : '禁用'
  await ElMessageBox.confirm(`确定要${target}用户「${row.username}」吗？`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning',
  })
  await batchUserStatus([row.id], enable ? 1 : 0)
  ElMessage.success(`${target}成功`)
  await loadList()
}

async function handleBatchStatus(enable: boolean): Promise<void> {
  const action = enable ? '启用' : '禁用'
  await ElMessageBox.confirm(`确定要${action}选中的 ${selectedIds.value.length} 个用户吗？`, '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning',
  })
  await batchUserStatus(selectedIds.value, enable ? 1 : 0)
  ElMessage.success(`${action}成功`)
  await loadList()
}

async function handleDelete(row: UserRow): Promise<void> {
  await ElMessageBox.confirm(`删除后不可恢复，确定要删除用户「${row.username}」吗？`, '提示', {
    confirmButtonText: '删除',
    cancelButtonText: '取消',
    type: 'error',
  })
  await deleteUser(row.id)
  ElMessage.success('删除成功')
  await loadList()
}

async function handleBatchDelete(): Promise<void> {
  await ElMessageBox.confirm(
    `删除后不可恢复，确定要删除选中的 ${selectedIds.value.length} 个用户吗？`,
    '提示',
    { confirmButtonText: '删除', cancelButtonText: '取消', type: 'error' },
  )
  await batchDeleteUsers(selectedIds.value)
  ElMessage.success('删除成功')
  await loadList()
}

async function handleResetPassword(row: UserRow): Promise<void> {
  await ElMessageBox.confirm(`确定要重置用户「${row.username}」的密码吗？`, '提示', {
    confirmButtonText: '重置',
    cancelButtonText: '取消',
    type: 'warning',
  })
  const data = await resetUserPassword(row.id)
  // 默认密码明文仅回传一次，需人工转告（04 A-M07）
  await ElMessageBox.alert(
    `新密码：<strong>${data.defaultPassword}</strong><br/>请妥善保存并转告该用户，此密码不会再次显示。`,
    '密码重置成功',
    { dangerouslyUseHTMLString: true, confirmButtonText: '我已保存' },
  )
}

// ---------- 详情抽屉 ----------
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<UserDetailResponse | null>(null)

async function openDetail(row: UserRow): Promise<void> {
  detailVisible.value = true
  detailLoading.value = true
  try {
    detail.value = await getUserDetail(row.id)
  } finally {
    detailLoading.value = false
  }
}

onMounted(async () => {
  roleOptions.value = await getRoleOptions()
  await loadList()
})
</script>

<template>
  <div class="page">
    <!-- 筛选栏 -->
    <el-card shadow="never" class="filter-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          placeholder="搜索用户名/手机号..."
          clearable
          class="filter-keyword"
          @keyup.enter="handlePageChange(1)"
          @clear="handlePageChange(1)"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="filters.roleId" placeholder="全部角色" clearable class="filter-select" @change="handlePageChange(1)">
          <el-option v-for="role in roleOptions" :key="role.id" :label="role.name" :value="role.id" />
        </el-select>
        <el-select v-model="filters.status" placeholder="全部状态" clearable class="filter-select" @change="handlePageChange(1)">
          <el-option label="已启用" :value="1" />
          <el-option label="已禁用" :value="0" />
        </el-select>
        <el-button type="primary" @click="handlePageChange(1)">
          <el-icon><Search /></el-icon>查询
        </el-button>
        <el-button @click="resetFilters"><el-icon><RefreshLeft /></el-icon>重置</el-button>
        <div class="filter-actions">
          <el-button v-permission="'user:add'" type="primary" @click="openCreate">
            <el-icon><Plus /></el-icon>新增用户
          </el-button>
        </div>
      </div>
    </el-card>

    <!-- 批量操作 -->
    <el-card shadow="never" class="table-card">
      <div class="batch-bar">
        <span class="batch-info">已选择 <b>{{ selectedIds.length }}</b> 项</span>
        <el-button v-permission="'user:edit'" :disabled="!selectedIds.length" @click="handleBatchStatus(true)"><el-icon><CircleCheck /></el-icon>批量启用</el-button>
        <el-button v-permission="'user:edit'" :disabled="!selectedIds.length" @click="handleBatchStatus(false)"><el-icon><CircleClose /></el-icon>批量禁用</el-button>
        <el-button v-permission="'user:disable'" type="danger" plain :disabled="!selectedIds.length" @click="handleBatchDelete">
          <el-icon><Delete /></el-icon>批量删除
        </el-button>
      </div>

      <el-table v-loading="loading" :data="rows" @selection-change="handleSelectionChange" empty-text="没有找到匹配的用户">
        <el-table-column type="selection" width="48" />
        <el-table-column label="用户" min-width="180">
          <template #default="{ row }">
            <div class="user-cell">
              <span class="user-avatar">{{ row.username.charAt(0).toUpperCase() }}</span>
              <div class="user-meta">
                <span class="user-name">
                  {{ row.username }}
                  <el-tag v-if="row.isBuiltin === 1" size="small" type="warning" effect="plain">内置</el-tag>
                </span>
                <span class="user-sub">{{ row.email || '—' }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="mobile" label="手机号" width="130" />
        <el-table-column label="角色" width="130">
          <template #default="{ row }">{{ row.roleName }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-switch
              v-permission="'user:edit'"
              :model-value="row.status === 1"
              :disabled="row.id === userStore.profile?.id"
              active-text="启用"
              inactive-text="禁用"
              inline-prompt
              @change="toggleStatus(row)"
            />
          </template>
        </el-table-column>
        <el-table-column label="最后登录" width="170">
          <template #default="{ row }">{{ formatDateTime(row.lastLoginAt) }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="330" fixed="right">
          <template #default="{ row }">
            <el-button v-permission="'user:edit'" link type="primary" @click="openEdit(row)"><el-icon><EditPen /></el-icon>编辑</el-button>
            <el-button v-permission="'user:edit'" link type="warning" @click="handleResetPassword(row)"><el-icon><Key /></el-icon>重置密码</el-button>
            <el-button link type="info" @click="openDetail(row)"><el-icon><View /></el-icon>详情</el-button>
            <el-button
              v-if="row.isBuiltin !== 1 && row.id !== userStore.profile?.id"
              v-permission="'user:disable'"
              link
              type="danger"
              @click="handleDelete(row)"
            ><el-icon><Delete /></el-icon>删除</el-button>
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

    <!-- 新增 / 编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="editingId === null ? '新增用户' : '编辑用户'" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="请输入用户名" maxlength="50" />
        </el-form-item>
        <el-form-item label="手机号" prop="mobile">
          <el-input v-model="form.mobile" placeholder="请输入手机号" maxlength="11" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="选填" maxlength="100" />
        </el-form-item>
        <el-form-item label="角色" prop="roleId">
          <el-select v-model="form.roleId" placeholder="请选择角色" :disabled="editingBuiltin" style="width: 100%">
            <el-option v-for="role in roleOptions" :key="role.id" :label="role.name" :value="role.id" />
          </el-select>
          <div v-if="editingBuiltin" class="form-tip">内置账号角色只读，不可修改</div>
        </el-form-item>
        <el-form-item v-if="editingId === null" label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="至少 6 位字符" maxlength="20" />
        </el-form-item>
        <el-form-item v-else label="新密码" prop="newPassword">
          <el-input v-model="form.newPassword" type="password" show-password placeholder="留空保持原密码不变，修改请至少输入 6 位" maxlength="20" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status" :disabled="editingId !== null && editingId === userStore.profile?.id">
            <el-radio :value="1">已启用</el-radio>
            <el-radio :value="0">已禁用</el-radio>
          </el-radio-group>
          <div v-if="editingId !== null && editingId === userStore.profile?.id" class="form-tip">不能禁用当前登录账号</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button type="primary" :loading="dialogSaving" @click="submitForm">
          <el-icon><Check /></el-icon>{{ editingId === null ? '确认新增' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" title="用户详情" size="420px">
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <div class="detail-head">
            <img v-if="detail.avatarUrl" :src="detail.avatarUrl" class="detail-avatar" alt="头像" />
            <span v-else class="detail-avatar detail-avatar-char">{{ detail.username.charAt(0).toUpperCase() }}</span>
            <div>
              <div class="detail-name">{{ detail.username }}</div>
              <el-tag :type="detail.status === 1 ? 'success' : 'info'" size="small">
                {{ detail.status === 1 ? '已启用' : '已禁用' }}
              </el-tag>
            </div>
          </div>
          <el-descriptions :column="1" border class="detail-desc">
            <el-descriptions-item label="手机号">{{ detail.mobile || '—' }}</el-descriptions-item>
            <el-descriptions-item label="邮箱">{{ detail.email || '—' }}</el-descriptions-item>
            <el-descriptions-item label="角色">{{ detail.roleName }}</el-descriptions-item>
            <el-descriptions-item label="最后登录">{{ formatDateTimeFull(detail.lastLoginAt) }}</el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ formatDateTimeFull(detail.createdAt) }}</el-descriptions-item>
          </el-descriptions>
          <div class="detail-logs-title">最近操作</div>
          <el-empty v-if="!detail.recentLogs.length" description="暂无操作记录" :image-size="60" />
          <el-timeline v-else class="detail-logs">
            <el-timeline-item v-for="log in detail.recentLogs" :key="log.id" :timestamp="formatDateTime(log.createdAt)">
              {{ log.action }} · {{ log.targetType }}「{{ log.targetName }}」
            </el-timeline-item>
          </el-timeline>
        </template>
      </div>
    </el-drawer>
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
  width: 240px;
}
.filter-select {
  width: 150px;
}
.filter-actions {
  margin-left: auto;
}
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
.user-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}
.user-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: linear-gradient(135deg, #667eea, #764ba2);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
  font-weight: 600;
  flex-shrink: 0;
}
.user-meta {
  display: flex;
  flex-direction: column;
}
.user-name {
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}
.user-sub {
  font-size: 12px;
  color: var(--text-secondary);
}
.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
.form-tip {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.6;
}
.detail-body {
  min-height: 200px;
}
.detail-head {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
}
.detail-avatar {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  object-fit: cover;
}
.detail-avatar-char {
  background: linear-gradient(135deg, #667eea, #764ba2);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  font-weight: 600;
}
.detail-name {
  font-size: 17px;
  font-weight: 600;
  margin-bottom: 6px;
}
.detail-desc {
  margin-bottom: 20px;
}
.detail-logs-title {
  font-weight: 600;
  margin-bottom: 12px;
}
.detail-logs {
  padding-left: 4px;
}
</style>
