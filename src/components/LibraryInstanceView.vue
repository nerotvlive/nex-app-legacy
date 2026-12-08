<script setup lang="ts">
import {computed, onMounted, ref} from 'vue';
import MenuBar from '@/components/MenuBar.vue';
import InstanceAbout from '@/components/InstanceAbout.vue';
import LibraryInstanceSettings from '@/components/LibraryInstanceSettings.vue';
import {api} from '@/api';
import {isBusy, launchLabel, type InstanceDetails, type InstanceWrapper} from '@/assets/zyneonstudios/scripts/types';
import '@/assets/zyneonstudios/styles/components/LibraryInstanceView.css';

const props = defineProps<{menuDisabled?:boolean, instance:InstanceWrapper}>();
const emit = defineEmits<{play:[instance:InstanceWrapper], deleted:[]}>();
const tabs = ['About', 'Mods', 'Resource packs', 'Shaders', 'Worlds', 'Servers'] as const;
const paths = {'Mods':'mods/', 'Resource packs':'resourcepacks/', 'Shaders':'shaderpacks/', 'Worlds':'saves/'};
const tab = ref<typeof tabs[number]>('About');
const query = ref('');
const settings = ref(false);
const details = ref<InstanceDetails | null>(null);
const error = ref('');
const content = computed(() => {
  const section = tab.value;
  if (section === 'About' || section === 'Servers') return [];
  return details.value?.contents.filter(c => c.path.startsWith(paths[section]) &&
      [c.name,c.author,c.path,c.version].some(text => text?.toLowerCase().includes(query.value.toLowerCase()))) ?? [];
});

const catalogLink = computed(() => {
  const versions = props.instance.instance.versions;
  const types = {'Mods':'mod', 'Resource packs':'resourcepack', 'Shaders':'shader'} as const;
  const section = tab.value;
  if (section !== 'Mods' && section !== 'Resource packs' && section !== 'Shaders') return null;
  const loaders = ['fabric','forge','neoforge','quilt'] as const;
  const loader = section === 'Mods' ? loaders.find(name => versions[name]) : undefined;
  return {path:'/search', query:{type:types[section], instance:props.instance.key, versions:versions.minecraft, loaders:loader}};
});

async function load() {
  error.value = '';
  try { details.value = await api<InstanceDetails>(`/api/instances/${props.instance.key}`); }
  catch(e) { error.value = e instanceof Error ? e.message : 'Could not load instance details.'; }
}
async function folder() {
  try { await api(`/api/instances/${props.instance.key}/folder`, {method:'POST'}); }
  catch(e) { error.value = e instanceof Error ? e.message : 'Could not open folder.'; }
}
onMounted(load);
</script>

<template>
  <div class="h-full min-h-0 instance-view flex flex-col">
    <MenuBar :title="instance.instance.info.name" :menuDisabled="menuDisabled" class="w-full border-b relative z-10 zyn-bg-alt">
      <template #menu>
        <div class="flex gap-1">
          <button :disabled="isBusy(instance)" @click="emit('play',instance)" class="primary-action"><i class="bi bi-play-fill"></i> {{ launchLabel(instance) }}</button>
          <button @click="folder" class="icon-button" title="Open instance folder" aria-label="Open instance folder"><i class="bi bi-folder2"></i></button>
          <button @click="settings = !settings" :aria-pressed="settings" class="icon-button" title="Instance settings" aria-label="Instance settings"><i class="bi" :class="settings ? 'bi-x-lg' : 'bi-gear'"></i></button>
        </div>
      </template>
    </MenuBar>
    <p v-if="error" role="alert" class="px-4 py-2 text-red-300">{{error}} <button class="underline" @click="load">Retry</button></p>
    <p v-if="instance.status.state === 'failed'" role="status" class="px-4 py-2 text-amber-300">{{instance.status.message}}</p>
    <p v-if="!details && !error" class="p-6 text-zinc-400">Loading instance…</p>
    <div v-if="details" class="grow overflow-y-auto">
      <LibraryInstanceSettings v-if="settings" :instance="instance" :details="details" @saved="load" @deleted="emit('deleted')" />
      <template v-else>
        <header class="instance-header p-5 flex items-end min-h-40 bg-zinc-800 gap-4" :style="instance.instance.resources?.background ? {backgroundImage:`linear-gradient(transparent, #161619), url('${instance.instance.resources.background}')`} : {}">
          <img v-if="instance.instance.resources?.icon" :src="instance.instance.resources.icon" alt="" class="h-16 w-16 rounded-lg">
          <div>
            <h2 class="text-2xl font-bold">{{instance.instance.info.name}}</h2>
            <p class="text-sm">{{instance.instance.info.summary}}</p>
            <div class="flex flex-wrap gap-1 mt-2"><span v-for="(v,k) in instance.instance.versions" :key="k" class="rounded-md bg-zinc-900/80 px-2 py-1 text-xs capitalize">{{k}} {{v}}</span></div>
          </div>
        </header>
        <nav class="instance-tabs" aria-label="Instance content">
          <button v-for="t in tabs" :key="t" @click="tab = t; query = ''" :aria-pressed="tab === t">{{t}}</button>
        </nav>
        <section class="p-5">
          <template v-if="tab === 'About'">
            <InstanceAbout :source="details.about || instance.instance.info.description || instance.instance.info.summary || ''" />
            <div class="flex flex-wrap gap-2 mt-4"><span v-for="tag in instance.instance.meta.tags" :key="tag" class="text-xs px-2 py-1 rounded bg-zinc-700">{{tag}}</span></div>
          </template>
          <template v-else-if="tab === 'Servers'">
            <p v-if="!details.servers.length" class="text-zinc-400">No saved servers.</p>
            <div v-for="server in details.servers" :key="server.name + server.address" class="py-2 border-b border-zinc-700"><strong>{{server.name}}</strong> · {{server.address}}</div>
          </template>
          <template v-else>
            <div class="flex flex-wrap gap-2 mb-3 items-center">
              <RouterLink v-if="catalogLink" :to="catalogLink" class="bg-blue-600 hover:bg-blue-500 rounded-md px-3 py-2 text-sm"><i class="bi bi-search"></i> Find {{tab.toLowerCase()}}</RouterLink>
              <input v-model="query" class="bg-zinc-800 rounded px-3 py-2 text-sm" :placeholder="`Filter ${tab.toLowerCase()}…`" :aria-label="`Filter ${tab.toLowerCase()}`">
            </div>
            <p v-if="!content.length" class="text-zinc-400">{{query ? 'No matching items.' : 'No items installed.'}}</p>
            <div v-for="item in content" :key="item.path" class="border-b border-zinc-700 py-2">
              <strong>{{item.name}}</strong><div class="text-sm text-zinc-400 break-words">{{item.path}} · {{item.author}} · {{item.version}}</div>
            </div>
          </template>
        </section>
      </template>
    </div>
  </div>
</template>
