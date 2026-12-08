<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { openExternal } from '@/assets/zyneonstudios/scripts/shared'
const route = useRoute()
const url = computed(() => {
  try {
    const value = new URL(String(route.query.url))
    return ['http:', 'https:'].includes(value.protocol) ? value.href : ''
  } catch { return '' }
})
</script>
<template>
  <section class="m-8 space-y-4">
    <h1 class="text-2xl font-bold">External link</h1>
    <p v-if="url" class="break-all">{{ url }}</p>
    <button v-if="url" class="rounded bg-violet-600 px-4 py-2" @click="openExternal(url)">Open in browser</button>
    <RouterLink class="ml-4 underline" to="/dashboard">Back to dashboard</RouterLink>
  </section>
</template>
