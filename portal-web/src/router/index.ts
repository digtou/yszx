import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { getAccessToken } from '@/utils/token'

/**
 * 路由表（02 §3.3：公开区 / 登录区）。
 *
 * 公开区：首页、题库、登录注册；登录区：刷题、错题本、路线、AI 面试、个人中心。
 * 路由守卫只做前端导航控制，真正的认证由后端执行（CLAUDE.md §6.8）。
 */
const routes: RouteRecordRaw[] = [
  {
    path: '/',
    component: () => import('@/layouts/PortalLayout.vue'),
    children: [
      { path: '', name: 'home', component: () => import('@/views/home/HomeView.vue'), meta: { title: '首页' } },
      { path: 'questions', name: 'questions', component: () => import('@/views/questions/QuestionsView.vue'), meta: { title: '题库中心' } },
      { path: 'practice', name: 'practice', component: () => import('@/views/practice/PracticeView.vue'), meta: { title: '刷题练习', requiresAuth: true } },
      { path: 'wrong-book', name: 'wrong-book', component: () => import('@/views/wrong-book/WrongBookView.vue'), meta: { title: '错题本', requiresAuth: true } },
      { path: 'routes', name: 'routes', component: () => import('@/views/routes/RoutesView.vue'), meta: { title: '学习路线', requiresAuth: true } },
      { path: 'interview/config', name: 'interview-config', component: () => import('@/views/interview/InterviewConfigView.vue'), meta: { title: 'AI 面试配置', requiresAuth: true } },
      { path: 'interview/chat', name: 'interview-chat', component: () => import('@/views/interview/InterviewChatView.vue'), meta: { title: 'AI 模拟面试', requiresAuth: true } },
      { path: 'interview/report', name: 'interview-report', component: () => import('@/views/interview/InterviewReportView.vue'), meta: { title: '面试报告', requiresAuth: true } },
      { path: 'interview/history', name: 'interview-history', component: () => import('@/views/interview/InterviewHistoryView.vue'), meta: { title: '面试记录', requiresAuth: true } },
      { path: 'profile', name: 'profile', component: () => import('@/views/profile/ProfileView.vue'), meta: { title: '个人中心', requiresAuth: true } },
    ],
  },
  { path: '/login', name: 'login', component: () => import('@/views/auth/LoginView.vue'), meta: { title: '登录' } },
  { path: '/register', name: 'register', component: () => import('@/views/auth/RegisterView.vue'), meta: { title: '注册' } },
  { path: '/forgot-password', name: 'forgot-password', component: () => import('@/views/auth/ForgotPasswordView.vue'), meta: { title: '找回密码' } },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach((to) => {
  document.title = to.meta.title ? `${to.meta.title as string} - 云枢智学` : '云枢智学'
  if (to.meta.requiresAuth && !getAccessToken()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  return true
})

export default router
