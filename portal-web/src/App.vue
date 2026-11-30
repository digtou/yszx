<script setup lang="ts">
// 站点名称/Logo 由 P-S01 站点配置接口驱动（D4-23），见 stores/site.ts
import { useSiteStore } from '@/stores/site'

const site = useSiteStore()
void site.fetch()
</script>

<template>
  <router-view />
</template>
