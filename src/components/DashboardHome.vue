<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '@/api'
import { getApplicationStatus, isBusy, launchInstance, launchLabel, type InstanceWrapper } from '@/assets/zyneonstudios/scripts/types'
import { openExternal } from '@/assets/zyneonstudios/scripts/shared'
import MenuBar from '@/components/MenuBar.vue'
import GitHubCommitHistory from '@/components/third-party/GitHubCommitHistory.vue'
import logo from '@/assets/zyneonstudios/images/icon.png'
import '@/assets/zyneonstudios/styles/components/DashboardHome.css'

const router = useRouter()
const query = ref('')
const library = ref<InstanceWrapper[]>([])
const last = ref<InstanceWrapper>()
const account = ref('')
const release = ref('')
const loading = ref(true)
const launching = ref(false)
const error = ref('')
const categories = [
  { type: 'modpack', label: 'Modpacks', icon: 'bi-boxes' },
  { type: 'mod', label: 'Mods', icon: 'bi-puzzle' },
  { type: 'shader', label: 'Shaders', icon: 'bi-brightness-high' },
  { type: 'resourcepack', label: 'Resource packs', icon: 'bi-palette' },
]
async function loadLibrary() {
  error.value = ''
  loading.value = true
  try {
    const data = await api<{values: InstanceWrapper[]; lastKey?: string}>('/api/instances')
    library.value = data.values
    last.value = library.value.find(item => item.key === data.lastKey)
  } catch (e) { error.value = (e as Error).message }
  finally { loading.value = false }
}
async function play() {
  if (!last.value || launching.value) return
  launching.value = true
  try {
    last.value.status = await launchInstance(last.value)
    await router.push({path: '/library', query: {instance: last.value.key}})
  } catch (e) { error.value = (e as Error).message }
  finally { launching.value = false }
}
onMounted(() => {
  void loadLibrary()
  void getApplicationStatus().then(s => { release.value = s.status === 'online' ? [s.version.number, s.version.name].join(' · ') : '' })
  void api<{active: {name: string} | null}>('/api/accounts').then(s => { account.value = s.active?.name || '' }).catch(() => {})
})
</script>
<template>
  <div class="dashboard-view h-full flex flex-col">
    <MenuBar title="Dashboard" class="border-b zyn-bg-alt">
      <template #menu>
        <RouterLink class="account-link" to="/settings?section=accounts"><i class="bi bi-person-circle"/> {{ account || 'Minecraft account' }}</RouterLink>
      </template>
    </MenuBar>
    <main class="dashboard-scroll overflow-y-auto grow">
      <div class="dashboard-body">
        <section class="dashboard-hero">
          <img class="hero-art" :src="last?.instance.resources?.background || logo" :class="{ landscape: last?.instance.resources?.background }" alt=""/>
          <div class="hero-copy">
            <p class="text-sm text-violet-200">{{ last ? 'Last played' : 'Minecraft · Java Edition' }}</p>
            <h1>{{ last?.instance.info.name || 'Discover modpacks' }}</h1>
            <p v-if="last" class="text-zinc-200">Minecraft {{ last.instance.versions.minecraft }} · {{ last.instance.info.version }}</p>
            <div class="mt-4 flex gap-2 flex-wrap">
              <button v-if="last" class="primary" :disabled="launching || isBusy(last)" @click="play"><i class="bi bi-play-fill"/> {{ launchLabel(last) }}</button>
              <RouterLink v-else class="primary" to="/discover"><i class="bi bi-compass"/> Explore Discover</RouterLink>
              <RouterLink class="secondary" :to="last ? {path:'/library', query:{instance:last.key}} : '/library'"><i class="bi bi-collection"/> {{ last ? 'Instance details' : 'Open library' }}</RouterLink>
            </div>
          </div>
        </section>
        <p v-if="error" role="alert" class="text-red-300">{{ error }} <button class="underline" @click="loadLibrary">Reload library</button></p>
        <section>
          <div class="section-title"><h2>Find resources</h2></div>
          <form class="dashboard-search" role="search" @submit.prevent="router.push({path:'/search',query:{q:query.trim()}})">
            <i class="bi bi-search"/><input v-model="query" aria-label="Search resources" placeholder="Search modpacks, mods, shaders…" /><button type="submit">Search</button>
          </form>
          <div class="browse-types">
            <RouterLink v-for="category in categories" :key="category.type" :to="{path:'/search',query:{type:category.type}}"><i class="bi" :class="category.icon"/> {{category.label}} <i class="bi bi-arrow-up-right ml-auto"/></RouterLink>
          </div>
        </section>
        <section v-if="loading || library.length">
          <div class="section-title"><h2>Your library</h2><RouterLink to="/library">View all <i class="bi bi-arrow-right"/></RouterLink></div>
          <p v-if="loading" class="text-zinc-400">Loading instances…</p>
          <div v-else class="dashboard-instances">
            <RouterLink v-for="item in library.slice(0,6)" :key="item.key" :to="{path:'/library',query:{instance:item.key}}">
              <img v-if="item.instance.resources?.icon || item.instance.resources?.thumbnail" :src="item.instance.resources.icon || item.instance.resources.thumbnail" alt=""/>
              <i v-else class="bi bi-box"/>
              <div class="min-w-0"><strong class="block truncate">{{item.instance.info.name}}</strong><small>Minecraft {{item.instance.versions.minecraft}}</small></div>
            </RouterLink>
          </div>
        </section>
        <GitHubCommitHistory class="dashboard-history rounded-xl border border-zinc-700 p-5"/>
        <footer><span>NEX App <template v-if="release">· {{release}}</template></span><div>
          <button @click="openExternal('https://apex.zyneonstudios.com')">Website</button>
          <button @click="openExternal('https://discord.gg/Q2AEWfesZW')">Discord</button>
          <button @click="openExternal('https://github.com/nerotvlive/nex-app-legacy')">GitHub</button>
        </div></footer>
      </div>
    </main>
  </div>
</template>
