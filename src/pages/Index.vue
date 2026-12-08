<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'
import { api } from '@/api'

const route = useRoute()
const router = useRouter()
const pages = ['dashboard', 'library', 'discover', 'settings', 'downloads', 'search']
const requested = String(route.query.page || '').replace(/\.html$/, '')
async function openStartPage() {
  let page = requested
  if (!pages.includes(page)) {
    const legacy = localStorage.getItem('nexapp.legacy.startPage')
    page = legacy && pages.includes(legacy) ? legacy : 'dashboard'
    try {
      const saved = await api<{ page: string | null }>('/api/settings/start-page')
      if (saved.page && pages.includes(saved.page)) page = saved.page
      else if (legacy && pages.includes(legacy)) {
        await api('/api/settings/start-page', { method: 'PUT', body: JSON.stringify({ page: legacy }) })
      }
    } catch { /* The browser copy remains usable if the desktop server is offline. */ }
  }
  if (router.currentRoute.value.path === '/') {
    await router.replace({ path: '/' + page, query: route.query.st === 'account-settings' ? {section: 'accounts'} : {} })
  }
}
void openStartPage()
</script>
<template><div /></template>
