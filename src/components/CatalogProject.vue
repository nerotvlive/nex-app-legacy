<script setup lang="ts">
import {computed, onBeforeUnmount, onMounted, ref, watch} from 'vue'
import {useRoute} from 'vue-router'
import {api} from '@/api'
import {providers, type Project, type Release} from '@/assets/zyneonstudios/scripts/search'
import {fetchInstances, isBusy, type InstanceWrapper} from '@/assets/zyneonstudios/scripts/types/instances'
import {openExternal} from '@/assets/zyneonstudios/scripts/shared'
import CatalogArtwork from '@/components/CatalogArtwork.vue'

const props = defineProps<{project: Project; versions?: string[]; loaders?: string[]}>()
const emit = defineEmits<{close: []}>()
const route = useRoute()
const dialog = ref<HTMLDialogElement>()
const instances = ref<InstanceWrapper[]>([])
const target = ref('')
const releases = ref<Release[]>([])
const version = ref('')
const page = ref(0)
const more = ref(false)
const loading = ref(true)
const installing = ref(false)
const error = ref('')
const result = ref('')
const isPack = computed(() => props.project.type === 'modpack')
const release = computed(() => releases.value.find(r => r.id === version.value))
let generation = 0

async function load(append = false) {
  const token = ++generation
  error.value = ''
  loading.value = true
  if (!append) { page.value = 0; more.value = false; releases.value = []; version.value = '' }
  try {
    if (!isPack.value && !target.value) return
    const params = new URLSearchParams({source: props.project.source, id: props.project.id, type: props.project.type,
      instance: target.value, page: String(append ? page.value + 1 : 0)})
    props.versions?.forEach(value => params.append('versions',value))
    props.loaders?.forEach(value => params.append('loaders',value))
    const data = await api<{items: Release[]; more: boolean}>(`/api/catalog/releases?${params}`)
    if (token !== generation) return
    releases.value = append ? [...releases.value, ...data.items] : data.items
    if (append) page.value++
    if (!version.value) version.value = releases.value[0]?.id ?? ''
    more.value = data.more
  } catch (e) { if (token === generation) error.value = (e as Error).message }
  finally { if (token === generation) loading.value = false }
}

async function install() {
  if (installing.value || !release.value) return
  installing.value = true
  error.value = ''
  try {
    const p = props.project
    const data = await api<{message: string}>('/api/catalog/install', {method:'POST',
      body: JSON.stringify({source:p.source, id:p.id, type:p.type, release:version.value, instance:target.value})})
    result.value = data.message
  } catch(e) { error.value = (e as Error).message }
  finally { installing.value = false }
}
async function initialize() {
  loading.value = true
  error.value = ''
  if (isPack.value) { await load(); return }
  try {
    instances.value = await fetchInstances()
    const preferred = instances.value.find(i => i.key === route.query.instance && !isBusy(i))
    target.value = preferred?.key || instances.value.find(i => !isBusy(i))?.key || ''
    if (!target.value) loading.value = false
    else await load()
  } catch(e) { error.value = (e as Error).message; loading.value = false }
}
watch(target, () => { result.value = '' })
onMounted(() => { dialog.value?.showModal(); void initialize() })
onBeforeUnmount(() => { generation++; dialog.value?.close() })
</script>
<template>
  <dialog ref="dialog" class="project" :aria-label="project.title" @cancel="emit('close')" @click="($event.target === dialog) && emit('close')">
    <article>
      <header>
        <CatalogArtwork :project="project" class="project-art" />
        <div><small>{{ providers[project.source] }} · {{ project.type }}</small><h2>{{ project.title }}</h2><p>{{ project.author }}</p></div>
        <button aria-label="Close project" class="close" @click="emit('close')"><i class="bi bi-x-lg"></i></button>
      </header>
      <p class="description">{{ project.summary }}</p>
      <div class="tags"><span v-for="tag in project.tags" :key="tag">{{ tag }}</span></div>
      <button v-if="project.url" class="external" @click="openExternal(project.url)">View on {{ providers[project.source] }} <i class="bi bi-box-arrow-up-right"></i></button>
      <section>
        <label v-if="!isPack">Library instance
          <select v-model="target" :disabled="installing || !instances.length" @change="load()">
            <option v-if="!target" value="">Select an instance</option>
            <option v-for="item in instances" :key="item.key" :value="item.key" :disabled="isBusy(item)">{{ item.instance.info.name }} · {{ item.instance.versions.minecraft }}</option>
          </select>
        </label>
        <p v-if="loading" role="status">Loading releases…</p>
        <p v-else-if="!isPack && !target && !error"><RouterLink to="/library">Create or stop a library instance</RouterLink> to install this resource.</p>
        <p v-else-if="!releases.length && !error">No downloadable releases match this selection.</p>
        <label v-if="releases.length">Release
          <select v-model="version" :disabled="installing || !!result"><option v-for="r in releases" :key="r.id" :value="r.id">{{ r.name }}</option></select>
        </label>
        <button v-if="more" class="external" :disabled="loading || installing" @click="load(true)">Load older releases</button>
        <p v-if="release" class="release-info">{{ [...new Set([...release.games.slice(0, 6), ...release.loaders])].join(' · ') }}</p>
        <details v-if="!isPack && release?.dependencies.length">
          <summary>Required dependencies ({{ release.dependencies.length }})</summary>
          <p>Install these projects in the same instance.</p>
          <button v-for="dep in release.dependencies" :key="dep.id" class="external" @click="openExternal(dep.url)">Project {{ dep.id }} ↗</button>
        </details>
        <p v-if="error" role="alert">{{ error }} <button class="external" :disabled="installing" @click="initialize">Retry</button></p>
        <p v-if="result" role="status">{{ result }} <RouterLink to="/downloads">Downloads →</RouterLink></p>
        <button v-else class="install" :disabled="loading || installing || !release" @click="install"><i class="bi bi-download"></i> {{ installing ? 'Preparing installation…' : isPack ? 'Install modpack' : 'Install in instance' }}</button>
      </section>
    </article>
  </dialog>
</template>
<style scoped>
.project {
  margin: auto;
  max-height: 85vh;
  width: min(34rem,90vw);
  border: 1px solid #ffffff27;
  background: var(--zyn-bg-alt);
  color: #f5f4f7;
  border-radius: 1rem;
  box-shadow: 0 1.5rem 5rem #0008;
}

.project::backdrop {
  background: #08080cb8;
}

.project article {
  padding: 1.35rem;
}

.project header {
  display: flex;
  align-items: center;
  gap: .8rem;
}

.project header>div {
  flex: 1;
  min-width: 0;
}

.project-art {
  width: 3.75rem;
  border-radius: .7rem;
}

.project h2 {
  font-size: 1.35rem;
  font-weight: 700;
  line-height: 1.2;
}

.project small,.release-info {
  color: var(--color-zinc-400);
  font-size: .75rem;
}

.project header p,.project section p {
  font-size: .85rem;
  color: #c6c5cc;
}

.close {
  align-self: flex-start;
  border-radius: .4rem;
  padding: .3rem .6rem;
  background: #fff1;
  cursor: pointer;
}

.description {
  margin: 1rem 0;
  color: #e3dee8;
}

.tags {
  display: flex;
  flex-wrap: wrap;
  gap: .25rem;
}

.tags span {
  font-size: .68rem;
  background: #fff1;
  border-radius: .3rem;
  padding: .1rem .4rem;
}

.external,.project a {
  color: var(--color-blue-300);
  text-decoration: underline;
  cursor: pointer;
  font-size: .8rem;
}

.external {
  margin: .5rem .3rem 0 0;
}

.project section {
  display: grid;
  gap: .6rem;
  border-top: 1px solid #fff2;
  margin-top: .85rem;
  padding-top: 1rem;
}

.project label {
  display: grid;
  gap: .2rem;
  font-size: .8rem;
  font-weight: 600;
}

.project select {
  background: var(--zyn-bg-item);
  border-radius: .4rem;
  padding: .55rem;
  color: white;
  max-width: 100%;
}

.project .install {
  background: var(--color-blue-600);
  color: white;
  padding: .6rem;
  border-radius: .5rem;
  font-weight: 700;
  cursor: pointer;
}

.project .install:hover:enabled {
  background: var(--color-blue-500);
}

.project button:disabled {
  opacity: .45;
  cursor: default;
}

.project p[role=alert] {
  color: #ffb8ae;
}

.project details {
  font-size: .8rem;
}
</style>
