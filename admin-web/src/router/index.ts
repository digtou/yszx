import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { getAccessToken } from '@/utils/token'
import { useUserStore } from '@/stores/user'
import { isDevPreview } from '@/utils/devPreview'

/**
 * 管理端路由（02 §4.5、需求 §4.0：固定 4 组 11 项菜单）。
 *
 * 菜单按权限码动态生成（AdminLayout 内过滤）；未登录访问后台页面跳转登录页（需求 §4.0）。
 * 路由守卫只做前端导航控制，真正的身份认证与权限校验由后端执行（CLAUDE.md §6.8）。
 */
export const menuGroups = [
  {
    title: '概览',
    icon: 'Odometer',
    items: [{ path: '/dashboard', name: '数据看板', icon: 'DataLine', permission: 'dashboard:view' }],
  },
  {
    title: '内容管理',
    icon: 'FolderOpened',
    items: [
      { path: '/content/subjects', name: '学科管理', icon: 'Collection', permission: 'subject:view' },
      { path: '/content/courses', name: 'B站课程库', icon: 'VideoPlay', permission: 'course:view' },
      { path: '/content/questions', name: '题库管理', icon: 'Tickets', permission: 'question:view' },
      { path: '/content/question-bank', name: '面试题库管理', icon: 'ChatLineSquare', permission: 'interviewbank:view' },
      { path: '/content/routes', name: '学习路线', icon: 'Guide', permission: 'route:view' },
    ],
  },
  {
    title: '学员管理',
    icon: 'User',
    items: [{ path: '/student', name: '学员管理', icon: 'User', permission: 'student:view' }],
  },
  {
    title: '系统管理',
    icon: 'Tools',
    items: [
      { path: '/system/users', name: '用户管理', icon: 'UserFilled', permission: 'user:view' },
      { path: '/system/roles', name: '角色管理', icon: 'Lock', permission: null, superAdminOnly: true },
      { path: '/system/logs', name: '操作日志', icon: 'Document', permission: 'system:log_view' },
      { path: '/system/settings', name: '系统设置', icon: 'Setting', permission: 'system:setting' },
    ],
  },
]

const routes: RouteRecordRaw[] = [
  { path: '/login', name: 'login', component: () => import('@/views/login/LoginView.vue'), meta: { title: '后台登录' } },
  {
    path: '/',
    component: () => import('@/layouts/AdminLayout.vue'),
    children: [
      { path: '', redirect: '/dashboard' },
      { path: 'dashboard', name: 'dashboard', component: () => import('@/views/dashboard/DashboardView.vue'), meta: { title: '数据看板', permission: 'dashboard:view' } },
      { path: 'content/subjects', component: () => import('@/views/content/SubjectsView.vue'), meta: { title: '学科管理', permission: 'subject:view' } },
      { path: 'content/courses', component: () => import('@/views/content/CoursesView.vue'), meta: { title: 'B站课程库', permission: 'course:view' } },
      { path: 'content/questions', component: () => import('@/views/content/QuestionsView.vue'), meta: { title: '题库管理', permission: 'question:view' } },
      { path: 'content/question-bank', component: () => import('@/views/content/QuestionBankView.vue'), meta: { title: '面试题库管理', permission: 'interviewbank:view' } },
      { path: 'content/routes', component: () => import('@/views/content/RoutesView.vue'), meta: { title: '学习路线', permission: 'route:view' } },
      { path: 'student', component: () => import('@/views/student/StudentsView.vue'), meta: { title: '学员管理', permission: 'student:view' } },
      { path: 'system/users', component: () => import('@/views/system/UsersView.vue'), meta: { title: '用户管理', permission: 'user:view' } },
      { path: 'system/roles', component: () => import('@/views/system/RolesView.vue'), meta: { title: '角色管理', superAdminOnly: true } },
      { path: 'system/logs', component: () => import('@/views/system/LogsView.vue'), meta: { title: '操作日志', permission: 'system:log_view' } },
      { path: 'system/settings', component: () => import('@/views/system/SettingsView.vue'), meta: { title: '系统设置', permission: 'system:setting' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
]

const router = createRouter({
  // 与 Nginx /admin 分区一致（D20）
  history: createWebHistory('/admin/'),
  routes,
})

router.beforeEach(async (to) => {
  // 布局预览（仅 dev，生产构建编译期恒 false）：跳过登录，注入预览身份查看布局
  if (isDevPreview) {
    const userStore = useUserStore()
    if (!userStore.profile) userStore.applyDevPreview()
    return true
  }

  if (to.name !== 'login' && !getAccessToken()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }

  // 已有令牌但权限上下文未加载（页面刷新后）：回填 profile，菜单按权限码渲染依赖它
  if (to.name !== 'login') {
    const userStore = useUserStore()
    if (!userStore.profile) {
      try {
        await userStore.fetchProfile()
      } catch {
        return { name: 'login', query: { redirect: to.fullPath } }
      }
    }
  }
  return true
})

export default router
