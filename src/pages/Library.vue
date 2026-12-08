<script setup lang="ts">
import {computed, onMounted, onUnmounted, ref} from 'vue';
import {useRoute, useRouter} from 'vue-router';
import {api} from '@/api';
import '@/assets/zyneonstudios/styles/pages/Library.css';
import MenuView from '@/components/MenuView.vue';
import MenuBar from '@/components/MenuBar.vue';
import LibraryInstanceView from '@/components/LibraryInstanceView.vue';
import LibraryOverview from '@/components/LibraryOverview.vue';
import LibraryCreate from '@/components/LibraryCreate.vue';
import {fetchInstances, launchInstance, isBusy, matchesInstance, type InstanceWrapper, type LaunchStatus} from '@/assets/zyneonstudios/scripts/types';

const route = useRoute();
const router = useRouter();
const instances = ref<InstanceWrapper[]>([]);
const menuSearchQuery = ref('');
const loading = ref(true);
const error = ref('');
const notice = ref('');
const account = ref<string | null>(null);
const creating = ref(false);
const currentView = computed(() => typeof route.query.instance === 'string' ? route.query.instance : 'overview');
const activeInstance = computed(() => instances.value.find(i => i.key === currentView.value));
const filteredMenuInstances = computed(() => instances.value.filter(i => matchesInstance(i, menuSearchQuery.value)));

async function load(refresh = false) {
  loading.value = true;
  error.value = '';
  try {
    instances.value = await fetchInstances(refresh);
  } catch (e) {
    error.value = e instanceof Error ? e.message : 'Could not load the library.';
  } finally { loading.value = false; }
}

let polling = false;
async function poll() {
  if (polling || !instances.value.some(isBusy)) return;
  polling = true;
  try {
    const states = await api<Record<string, LaunchStatus>>('/api/instances/status');
    for (const item of instances.value) {
      const next = states[item.key];
      if (!next) continue;
      if (next.state !== item.status.state && next.message) {
        if (next.state === 'failed') error.value = next.message;
        else notice.value = next.message;
      }
      if (next.state === 'ready' && isBusy(item)) notice.value = 'Minecraft closed.';
      item.status = next;
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : 'Could not load launch status.';
  } finally { polling = false; }
}

let timer: number;
onMounted(() => {
  void load();
  api<{active: {name: string} | null}>('/api/accounts')
      .then(data => { account.value = data.active?.name || null; })
      .catch(() => { account.value = null; });
  timer = window.setInterval(poll, 1800);
});
onUnmounted(() => window.clearInterval(timer));

const showOverview = () => { creating.value = false; void router.push({path:'/library'}); };
const selectInstance = (item: InstanceWrapper) => {
  creating.value = false;
  void router.push({path:'/library', query: {instance: item.key}});
};
async function handlePlay(item: InstanceWrapper) {
  error.value = ''; notice.value = '';
  try {
    item.status = await launchInstance(item);
    notice.value = item.status.message;
  } catch (e) { error.value = e instanceof Error ? e.message : 'Launch failed.'; }
}
async function created(item: InstanceWrapper) {
  await load();
  selectInstance(item);
}
async function deleted() {
  showOverview();
  notice.value = 'Instance deleted.';
  await load();
}
</script>

<template>
  <div class="library h-full w-full">
    <MenuView>
      <template #menu="{ collapse, narrow }">
        <div class="flex flex-col h-full">
          <div class="flex gap-1 p-3 pb-1">
            <button @click="collapse" aria-label="Hide sidebar" title="Hide sidebar">
              <i class="bi bi-arrow-bar-left"></i>
            </button>
            <button @click="showOverview(); narrow && collapse()" class="grow" :class="{ active: !creating && currentView === 'overview' }" :aria-current="!creating && currentView === 'overview' ? 'page' : undefined">
              <i class="bi bi-grid-3x3-gap-fill"></i>
              Overview
            </button>
          </div>
          <div class="mx-3 pt-0 pb-1 border-b border-zinc-800">
            <div class="flex gap-1 pb-1">
              <button class="grow" :class="{ active: creating }" @click="creating = true; narrow && collapse()">
                <i class="bi bi-plus-lg"></i> Add Instance
              </button>
              <button :disabled="loading" @click="load(true)" title="Refresh library">
                <i class="bi bi-arrow-clockwise"></i>
              </button>
            </div>
            <input v-model="menuSearchQuery" type="search" aria-label="Filter sidebar instances" placeholder="Search instances…" class="text-white mb-1 text-xs w-full"/>
          </div>
          <div class="grow flex flex-col p-3 gap-1 pt-2 overflow-y-auto overflow-hidden">
            <button v-for="item in filteredMenuInstances" :key="item.key" @click="selectInstance(item); narrow && collapse()" class="shrink-0 flex items-center gap-2" :class="{ active: !creating && currentView === item.key }" :aria-current="!creating && currentView === item.key ? 'page' : undefined">
              <span class="w-5 h-5 rounded bg-zinc-700 flex items-center justify-center text-xs text-white overflow-hidden shrink-0">
                <img v-if="item.instance.resources?.icon" :src="item.instance.resources.icon" alt="" class="w-full h-full object-cover" />
                <i v-else class="bi bi-controller"></i>
              </span>
              <span class="truncate">{{ item.instance.info.name }}</span>
            </button>
          </div>
          <div class="pb-1 shadow-t">
            <div class="px-3 pt-1.5 pb-1 border-t border-zinc-800 relative">
              <strong class="text-xs uppercase tracking-wider text-zinc-400 block mb-1">Account</strong>
              <RouterLink to="/settings?section=accounts" class="block py-1 text-sm text-blue-300">
                {{ account || 'Sign in to Minecraft' }} <i class="bi bi-chevron-right"></i>
              </RouterLink>
            </div>
          </div>
        </div>
      </template>

      <template #content="{ collapsed }">
        <div class="h-full flex flex-col relative">
          <MenuBar v-if="creating || loading || (currentView !== 'overview' && !activeInstance)" :title="creating ? 'Add instance' : 'Library'" :menu-disabled="collapsed" />
          <LibraryCreate v-if="creating" @created="created" @cancel="showOverview"/>
          <p v-else-if="loading" class="p-6 text-zinc-400">Loading library…</p>
          <LibraryOverview v-else-if="currentView === 'overview'" :menuDisabled="collapsed" :instances="instances" @select="selectInstance" @play="handlePlay" />
          <LibraryInstanceView v-else-if="activeInstance" :menuDisabled="collapsed" :instance="activeInstance" :key="activeInstance.key"
            @play="handlePlay" @deleted="deleted"/>
          <div v-else class="p-6">Instance unavailable. <button @click="showOverview">Open overview</button></div>
          <p v-if="error || notice" :role="error ? 'alert' : 'status'" class="absolute bottom-3 left-3 right-3 z-10 rounded-md border border-zinc-700 px-3 py-2 text-sm shadow-lg flex gap-2 items-center" :class="error ? 'bg-red-950 text-red-200' : 'bg-zinc-800'">
            <span class="grow">{{ error || notice }}</span>
            <button @click="error ? error = '' : notice = ''" aria-label="Dismiss message" class="px-2">×</button>
          </p>
        </div>
      </template>
    </MenuView>
  </div>
</template>
