<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import type { TreeInstance } from 'element-plus'
import {
  createRole,
  deleteRole,
  getPermissionTree,
  getRoles,
  saveRolePermissions,
  type PermissionGroup,
  type RoleCard,
} from '@/api/modules/roles'

/**
 * 角色管理（04 §5.10 A-L01~A-L05）：仅超管可见（路由守卫 + 后端双重校验）。
 * 卡片展示角色、用户数、已授权权限标签；权限编辑为全量覆盖（X5）。
 */
const loading = ref(false)
const roles = ref<RoleCard[]>([])

/** 权限码 → 中文标签（分组名·操作名）与展示顺序，取自权限树（与数据库权限表同源） */
const permissionLabel = new Map<string, string>()
const permissionOrder = new Map<string, number>()

async function loadPermissionLabels(): Promise<void> {
  const tree = await getPermissionTree()
  let order = 0
  for (const group of tree.groups) {
    for (const leaf of group.permissions) {
      permissionLabel.set(leaf.code, `${group.name}·${leaf.name}`)
      permissionOrder.set(leaf.code, order++)
    }
  }
}

/** 角色已授权权限的中文标签，按权限树顺序展示 */
function permissionLabels(role: RoleCard): string[] {
  return [...role.permissions]
    .sort((a, b) => (permissionOrder.get(a) ?? Number.MAX_SAFE_INTEGER) - (permissionOrder.get(b) ?? Number.MAX_SAFE_INTEGER))
    .map((code) => permissionLabel.get(code) ?? code)
}

async function loadRoles(): Promise<void> {
  loading.value = true
  try {
    roles.value = await getRoles()
  } finally {
    loading.value = false
  }
}

// ---------- 新增角色 ----------
const createVisible = ref(false)
const createSaving = ref(false)
const createFormRef = ref<FormInstance>()
const createForm = reactive({ name: '', code: '', description: '' })

const createRules: FormRules = {
  name: [
    { required: true, message: '请输入角色名称', trigger: 'blur' },
    { max: 50, message: '角色名称长度不能超过 50', trigger: 'blur' },
  ],
  code: [
    { required: true, message: '请输入角色编码', trigger: 'blur' },
    {
      pattern: /^[a-z][a-z0-9_]{1,49}$/,
      message: '角色编码须为小写字母/数字/下划线，2~50 位',
      trigger: 'blur',
    },
  ],
  description: [{ max: 255, message: '角色描述长度不能超过 255', trigger: 'blur' }],
}

function openCreate(): void {
  createForm.name = ''
  createForm.code = ''
  createForm.description = ''
  createVisible.value = true
}

async function submitCreate(): Promise<void> {
  const valid = await createFormRef.value?.validate().catch(() => false)
  if (!valid) return
  createSaving.value = true
  try {
    await createRole({
      name: createForm.name.trim(),
      code: createForm.code.trim(),
      description: createForm.description.trim() || null,
    })
    ElMessage.success('新增角色成功')
    createVisible.value = false
    await loadRoles()
  } finally {
    createSaving.value = false
  }
}

// ---------- 删除角色 ----------
async function handleDelete(role: RoleCard): Promise<void> {
  await ElMessageBox.confirm(
    `确定要删除角色「${role.name}」吗？若角色下仍有用户将无法删除。`,
    '提示',
    { confirmButtonText: '删除', cancelButtonText: '取消', type: 'error' },
  )
  await deleteRole(role.id)
  ElMessage.success('删除成功')
  await loadRoles()
}

// ---------- 权限编辑（全量覆盖 X5） ----------
const permVisible = ref(false)
const permSaving = ref(false)
const permTreeRef = ref<TreeInstance>()
const permRole = ref<RoleCard | null>(null)
const permGroups = ref<PermissionGroup[]>([])
const permLoading = ref(false)

/** el-tree 节点：叶子为权限 id，分组仅作展示容器（全选/半选联动） */
interface PermTreeNode {
  id: string
  label: string
  leaf?: boolean
  disabled?: boolean
  children?: PermTreeNode[]
}

const permTreeData = ref<PermTreeNode[]>([])

async function openPermission(role: RoleCard): Promise<void> {
  permRole.value = role
  permVisible.value = true
  permLoading.value = true
  try {
    const tree = await getPermissionTree(role.id)
    permGroups.value = tree.groups
    // 超管角色内置全部权限，禁用勾选（不可裁剪，04 §5.10）
    const disabled = role.isSuperAdmin
    permTreeData.value = tree.groups.map((group) => ({
      id: `group-${group.id}`,
      label: group.name,
      disabled,
      children: group.permissions.map((leaf) => ({
        id: String(leaf.id),
        label: leaf.name,
        leaf: true,
        disabled,
      })),
    }))
    // 回显勾选：仅叶子（分组勾选状态由 tree 自行推导）
    const checkedKeys = tree.groups.flatMap((group) =>
      group.permissions.filter((leaf) => leaf.checked).map((leaf) => String(leaf.id)),
    )
    requestAnimationFrame(() => {
      permTreeRef.value?.setCheckedKeys(checkedKeys)
    })
  } finally {
    permLoading.value = false
  }
}

async function submitPermissions(): Promise<void> {
  if (!permRole.value) return
  permSaving.value = true
  try {
    // 半选的父节点一并返回，由后端按 X5 自动补分组行（前端只取全选叶子）
    const keys = permTreeRef.value
      ?.getCheckedKeys(false)
      .map(Number)
      .filter((key) => key > 0)
    await saveRolePermissions(permRole.value.id, keys ?? [])
    ElMessage.success('权限保存成功')
    permVisible.value = false
    await loadRoles()
  } finally {
    permSaving.value = false
  }
}

onMounted(async () => {
  await loadPermissionLabels()
  await loadRoles()
})
</script>

<template>
  <div class="page">
    <el-card shadow="never" class="header-card">
      <div class="header-bar">
        <div>
          <div class="page-title">角色管理</div>
          <div class="page-sub">共 {{ roles.length }} 个角色 · 每个角色对应一组功能权限（仅超级管理员可操作）</div>
        </div>
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>新增角色
        </el-button>
      </div>
    </el-card>

    <el-empty v-if="!loading && !roles.length" description="暂无角色数据，点击右上角新增角色" />

    <div v-loading="loading" class="role-grid">
      <el-card v-for="role in roles" :key="role.id" shadow="hover" class="role-card">
        <div class="role-head">
          <div>
            <div class="role-name">
              {{ role.name }}
              <el-tag v-if="role.isSuperAdmin" size="small" type="danger" effect="plain">内置</el-tag>
            </div>
            <div class="role-code">{{ role.code }}</div>
          </div>
          <div class="role-count">
            <b>{{ role.userCount }}</b>
            <span>个用户</span>
          </div>
        </div>
        <div class="role-desc">{{ role.description || '暂无描述' }}</div>
        <div class="perm-tags">
          <template v-if="role.isSuperAdmin">
            <el-tag size="small" type="danger" effect="light">全部权限</el-tag>
          </template>
          <template v-else-if="role.permissions.length">
            <el-tag v-for="label in permissionLabels(role)" :key="label" size="small" effect="plain" class="perm-tag">
              {{ label }}
            </el-tag>
          </template>
          <span v-else class="perm-empty">暂无权限</span>
        </div>
        <div class="role-actions">
          <el-button type="primary" plain size="small" @click="openPermission(role)"><el-icon><Key /></el-icon>编辑权限</el-button>
          <el-button v-if="!role.isSuperAdmin" type="danger" plain size="small" @click="handleDelete(role)"><el-icon><Delete /></el-icon>删除</el-button>
        </div>
      </el-card>
    </div>

    <!-- 新增角色弹窗 -->
    <el-dialog v-model="createVisible" title="新增角色" width="480px" destroy-on-close>
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="90px">
        <el-form-item label="角色名称" prop="name">
          <el-input v-model="createForm.name" placeholder="请输入角色名称" maxlength="50" />
        </el-form-item>
        <el-form-item label="角色编码" prop="code">
          <el-input v-model="createForm.code" placeholder="如 content_editor（小写字母/数字/下划线）" maxlength="50" />
        </el-form-item>
        <el-form-item label="角色描述" prop="description">
          <el-input v-model="createForm.description" type="textarea" :rows="3" placeholder="选填" maxlength="255" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button type="primary" :loading="createSaving" @click="submitCreate"><el-icon><Check /></el-icon>确定</el-button>
      </template>
    </el-dialog>

    <!-- 权限树弹窗 -->
    <el-dialog v-model="permVisible" :title="`编辑权限 · ${permRole?.name ?? ''}`" width="520px" destroy-on-close>
      <el-alert
        v-if="permRole?.isSuperAdmin"
        type="warning"
        :closable="false"
        show-icon
        title="超级管理员内置全部权限，不可裁剪"
        class="perm-alert"
      />
      <div v-loading="permLoading" class="perm-tree-wrap">
        <el-tree
          ref="permTreeRef"
          :data="permTreeData"
          node-key="id"
          show-checkbox
          default-expand-all
          :expand-on-click-node="false"
        />
      </div>
      <template #footer>
        <el-button @click="permVisible = false"><el-icon><Close /></el-icon>取消</el-button>
        <el-button type="primary" :loading="permSaving" :disabled="permRole?.isSuperAdmin" @click="submitPermissions">
          <el-icon><Check /></el-icon>保存权限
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
.role-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 16px;
  min-height: 200px;
}
.role-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}
.role-name {
  font-size: 16px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 8px;
}
.role-code {
  font-size: 12px;
  color: var(--text-secondary);
  margin-top: 4px;
  font-family: 'JetBrains Mono', Consolas, monospace;
}
.role-count {
  text-align: right;
  display: flex;
  flex-direction: column;
}
.role-count b {
  font-size: 20px;
  color: var(--color-primary);
}
.role-count span {
  font-size: 12px;
  color: var(--text-secondary);
}
.role-desc {
  margin: 12px 0;
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.6;
  min-height: 40px;
}
.perm-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  min-height: 48px;
  align-content: flex-start;
}
.perm-empty {
  font-size: 12px;
  color: var(--text-secondary);
}
.role-actions {
  margin-top: 14px;
  display: flex;
  gap: 8px;
}
.perm-alert {
  margin-bottom: 12px;
}
.perm-tree-wrap {
  max-height: 420px;
  overflow: auto;
  border: 1px solid var(--border-color);
  border-radius: 6px;
  padding: 8px 4px;
}
</style>
