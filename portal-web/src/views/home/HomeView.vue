<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useSiteStore } from '@/stores/site'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const site = useSiteStore()
const user = useUserStore()

/** 快速开始入口（需求 §3.1；业务接口落地前先按路由跳转） */
const quickStarts = [
  { icon: '📝', title: '随机练习10题', desc: '检验当前水平', action: () => router.push('/practice') },
  { icon: '🤖', title: '开始AI面试', desc: '模拟真实面试', action: () => router.push('/interview/config') },
  { icon: '📚', title: '继续上次学习', desc: '断点续练', action: () => router.push('/practice') },
  { icon: '🗺️', title: '规划学习路线', desc: '系统化提升', action: () => router.push('/routes') },
]

const features = [
  { icon: '📖', title: '海量题库', desc: '分学科分阶段练习，覆盖 AI 全栈知识' },
  { icon: '🎤', title: 'AI模拟面试', desc: '智能出题、实时评分、生成面试报告' },
  { icon: '✏️', title: '刷题练习', desc: '顺序/随机模式，简答 AI 批改' },
  { icon: '🧭', title: '学习路线', desc: 'B站课程规划，按序学习' },
]
</script>

<template>
  <div class="home">
    <!-- Hero -->
    <section class="hero">
      <div class="container">
        <h1>AI 赋能的智能面试训练平台</h1>
        <p class="hero-sub">刷题 → 错题 → AI 面试 → 报告 → 补强，一站式求职训练闭环</p>
        <div class="hero-actions">
          <el-button size="large" type="primary" @click="router.push('/questions')">海量题库</el-button>
          <el-button size="large" @click="router.push('/interview/config')">开始AI面试</el-button>
        </div>
        <div class="hero-stats">
          <div class="stat"><b>1000+</b><span>精选面试题</span></div>
          <div class="stat"><b>500+</b><span>注册学员</span></div>
          <div class="stat"><b>3000+</b><span>AI面试次数</span></div>
          <div class="stat"><b>98%</b><span>好评率</span></div>
        </div>
      </div>
    </section>

    <!-- 快速开始 -->
    <section class="section">
      <div class="container">
        <div class="section-title"><h2>快速开始</h2></div>
        <div class="card-grid">
          <div v-for="item in quickStarts" :key="item.title" class="quick-card" @click="item.action()">
            <div class="quick-icon">{{ item.icon }}</div>
            <h3>{{ item.title }}</h3>
            <p>{{ item.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- 核心功能 -->
    <section class="section alt">
      <div class="container">
        <div class="section-title"><h2>核心功能</h2></div>
        <div class="card-grid">
          <div v-for="item in features" :key="item.title" class="feature-card">
            <div class="quick-icon">{{ item.icon }}</div>
            <h3>{{ item.title }}</h3>
            <p>{{ item.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <section class="section cta">
      <div class="container">
        <h2>准备好了吗？</h2>
        <el-button v-if="!user.isLoggedIn" size="large" type="primary" @click="router.push('/register')">
          立即注册，开始训练
        </el-button>
        <el-button v-else size="large" type="primary" @click="router.push('/practice')">
          继续训练
        </el-button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.hero {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  color: #fff;
  padding: 72px 0;
  text-align: center;
}
.hero h1 {
  font-size: 36px;
  margin: 0 0 12px;
}
.hero-sub {
  font-size: 16px;
  opacity: 0.9;
  margin: 0 0 24px;
}
.hero-actions {
  display: flex;
  gap: 12px;
  justify-content: center;
}
.hero-stats {
  display: flex;
  justify-content: center;
  gap: 48px;
  margin-top: 40px;
}
.stat b {
  display: block;
  font-size: 26px;
}
.stat span {
  font-size: 13px;
  opacity: 0.85;
}
.container {
  max-width: 1200px;
  margin: 0 auto;
  padding: 0 16px;
}
.section {
  padding: 48px 0;
}
.section.alt {
  background: var(--bg-section);
}
.section-title h2 {
  margin: 0 0 24px;
  font-size: 24px;
}
.card-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.quick-card,
.feature-card {
  background: var(--bg-primary);
  border: 1px solid var(--border-color);
  border-radius: 10px;
  padding: 24px;
  cursor: pointer;
  transition: box-shadow 0.2s;
}
.quick-card:hover,
.feature-card:hover {
  box-shadow: 0 6px 20px rgb(102 126 234 / 15%);
}
.feature-card {
  cursor: default;
}
.quick-icon {
  font-size: 28px;
  margin-bottom: 12px;
}
.quick-card h3,
.feature-card h3 {
  margin: 0 0 8px;
  font-size: 16px;
}
.quick-card p,
.feature-card p {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary);
}
.cta {
  text-align: center;
}
.cta h2 {
  margin: 0 0 16px;
}
@media (max-width: 900px) {
  .card-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .hero-stats {
    gap: 20px;
    flex-wrap: wrap;
  }
}
</style>
