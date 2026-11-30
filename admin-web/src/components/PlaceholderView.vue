<script setup lang="ts">
defineProps<{
  title: string
  contract: string
}>()
</script>

<template>
  <div class="placeholder-view">
    <div class="placeholder-icon">🚧</div>
    <h2>{{ title }}</h2>
    <p class="contract">契约：{{ contract }}</p>
    <p class="hint">模块骨架已就位，等待业务开发接入。</p>
  </div>
</template>

<style scoped>
.placeholder-view {
  min-height: 60vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--text-secondary);
  background: #fff;
  border-radius: 8px;
}
.placeholder-icon {
  font-size: 48px;
}
.placeholder-view h2 {
  color: var(--text-primary);
  margin: 0;
}
.contract,
.hint {
  font-size: 13px;
  margin: 0;
}
</style>
