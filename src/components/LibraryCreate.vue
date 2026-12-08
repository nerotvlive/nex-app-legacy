<script setup lang="ts">
import {computed, ref, watch} from 'vue';
import {api} from '@/api';
import type {InstanceWrapper} from '@/assets/zyneonstudios/scripts/types';

const emit = defineEmits<{created:[item:InstanceWrapper], cancel:[]}>();
const loaders = ['vanilla', 'experimental', 'fabric', 'forge', 'neoforge', 'quilt'];
const name = ref('');
const loader = ref('vanilla');
const minecraft = ref('');
const loaderVersion = ref('');
const games = ref<string[]>([]);
const versions = ref<string[]>([]);
const error = ref('');
const loadingGames = ref(false);
const loadingLoaders = ref(false);
const creating = ref(false);
const revision = ref(0);
const needsLoader = computed(() => !['vanilla','experimental'].includes(loader.value));

watch([loader, revision], async ([type], _, onCleanup) => {
  const request = new AbortController();
  onCleanup(() => request.abort());
  loadingGames.value = true;
  error.value = ''; games.value = []; minecraft.value = '';
  try {
    games.value = await api<string[]>(`/api/instances/versions?loader=${type}`, {signal:request.signal});
    minecraft.value = games.value[0] || '';
    if (!minecraft.value) error.value = 'No Minecraft versions available.';
  } catch (e) {
    if (!request.signal.aborted) error.value = e instanceof Error ? e.message : 'Could not load versions.';
  } finally { if (!request.signal.aborted) loadingGames.value = false; }
}, {immediate:true});

watch([loader,minecraft], async ([type,game], _, onCleanup) => {
  const request = new AbortController();
  onCleanup(() => request.abort());
  versions.value = []; loaderVersion.value = ''; loadingLoaders.value = false;
  if (!needsLoader.value || !game) return;
  loadingLoaders.value = true;
  error.value = '';
  try {
    versions.value = await api<string[]>(`/api/instances/versions?loader=${type}&minecraft=${encodeURIComponent(game!)}`, {signal:request.signal});
    loaderVersion.value = versions.value[0] || '';
    if (!loaderVersion.value) error.value = 'No compatible loader versions available.';
  } catch (e) {
    if (!request.signal.aborted) error.value = e instanceof Error ? e.message : 'Could not load versions.';
  } finally { if (!request.signal.aborted) loadingLoaders.value = false; }
});

async function create() {
  creating.value = true; error.value = '';
  try {
    const body = JSON.stringify({name:name.value, loader:loader.value, minecraft:minecraft.value, loaderVersion:loaderVersion.value});
    emit('created', await api<InstanceWrapper>('/api/instances', {method:'POST', body}));
  } catch (e) { error.value = e instanceof Error ? e.message : 'Could not create instance.'; }
  finally { creating.value = false; }
}
</script>

<template>
  <div class="grow overflow-y-auto p-6">
    <form aria-label="Add instance" class="max-w-lg rounded-xl border border-zinc-700 bg-zinc-800 p-6 flex flex-col gap-4" @submit.prevent="create">
      <label>Name <input required maxlength="100" v-model="name" autofocus placeholder="Instance name"></label>
      <label>Loader <select v-model="loader"><option v-for="type in loaders" :key="type" :value="type">{{type}}</option></select></label>
      <label>Minecraft version <select required v-model="minecraft" :disabled="loadingGames"><option v-if="loadingGames" value="">Loading…</option><option v-for="v in games" :key="v">{{v}}</option></select></label>
      <label v-if="needsLoader">Loader version <select required v-model="loaderVersion" :disabled="loadingLoaders"><option v-if="loadingLoaders" value="">Loading…</option><option v-for="v in versions" :key="v">{{v}}</option></select></label>
      <p v-if="error" class="text-red-300 text-sm" role="alert">{{error}} <button type="button" class="underline" @click="revision++">Reload versions</button></p>
      <div class="flex gap-2">
        <button class="bg-blue-600 rounded-md px-4 py-2 disabled:opacity-50" :disabled="creating || !name.trim() || !minecraft || (needsLoader && !loaderVersion)">{{creating ? 'Creating…' : 'Create instance'}}</button>
        <button class="rounded-md bg-zinc-700 px-4 py-2" :disabled="creating" type="button" @click="emit('cancel')">Cancel</button>
      </div>
    </form>
  </div>
</template>
<style scoped>
label { display: grid; gap: .35rem; font-size: .9rem; }
input,select { color: white; background: #222226; border: 1px solid #52525b; padding: .55rem; border-radius: .4rem; }
</style>
