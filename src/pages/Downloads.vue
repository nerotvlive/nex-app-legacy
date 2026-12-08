<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { api } from '@/api'
import MenuBar from '@/components/MenuBar.vue'

interface Transfer { id: string; name: string; state: string; percent: number; bytes: number; size: number; speed: number; canPause: boolean; error?: string }
const transfers = ref<Transfer[]>([])
const loading = ref(true)
const error = ref('')
const actionError = ref('')
const pending = ref('')
let timer: ReturnType<typeof setTimeout>
let mounted = false
async function refresh() {
  try {
    transfers.value = await api('/api/downloads')
    error.value = ''
  } catch (e) { error.value = (e as Error).message }
  finally {
    loading.value = false
    if (mounted) timer = setTimeout(refresh, 1500)
  }
}
async function control(item: Transfer, action: string) {
  pending.value = item.id
  actionError.value = ''
  try {
    const updated = await api<Transfer>(`/api/downloads/${item.id}/${action}`, {method: 'POST'})
    transfers.value = transfers.value.map(t => t.id === updated.id ? updated : t)
  } catch (e) { actionError.value = (e as Error).message }
  finally { pending.value = '' }
}
const terminal = ['FINISHED', 'FAILED', 'CANCELLED']
const mb = (value: number) => (value / 1048576).toFixed(1)
onMounted(() => { mounted = true; void refresh() })
onUnmounted(() => { mounted = false; clearTimeout(timer) })
</script>
<template>
  <div class="h-full flex flex-col">
    <MenuBar title="Downloads" class="border-b" />
    <main class="p-6 overflow-auto space-y-3">
      <p v-if="error || actionError" role="alert" class="text-red-300">{{ error || actionError }}</p>
      <p v-if="loading">Loading downloads…</p>
      <div v-else-if="!transfers.length && !error" class="rounded-xl border border-zinc-700 bg-zinc-800 p-6">
        <h2 class="font-semibold">No downloads yet</h2>
        <RouterLink class="text-violet-300 underline" to="/discover">Browse Discover</RouterLink>
      </div>
      <article v-for="item in transfers" :key="item.id" class="bg-zinc-800 border border-zinc-700 rounded-xl p-4">
        <div class="flex items-center justify-between gap-3">
          <h2 class="font-semibold break-all">{{ item.name }}</h2>
          <span class="text-sm capitalize text-zinc-300">{{ item.state.toLowerCase() }}</span>
        </div>
        <progress v-if="!terminal.includes(item.state)" class="w-full accent-violet-500" max="100" :value="item.percent"/>
        <div class="flex flex-wrap items-center justify-between gap-3 text-sm mt-2">
          <span v-if="item.error" class="text-red-300">{{ item.error }}</span>
          <span v-else-if="item.size > 0">{{ mb(item.bytes) }} / {{ mb(item.size) }} MiB <template v-if="item.state === 'RUNNING'">· {{ item.speed.toFixed(1) }} MiB/s</template></span>
          <span v-else>{{ item.percent }}%</span>
          <div class="flex gap-4" v-if="!terminal.includes(item.state)">
            <button v-if="item.state === 'RUNNING' && item.canPause" :disabled="!!pending" @click="control(item,'pause')">Pause</button>
            <button v-if="item.state === 'PAUSED'" :disabled="!!pending" @click="control(item,'resume')">Resume</button>
            <button :disabled="!!pending" @click="control(item,'cancel')">Cancel</button>
          </div>
        </div>
      </article>
    </main>
  </div>
</template>
