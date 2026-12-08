<script setup lang="ts">
import {computed, onBeforeUnmount, onMounted, ref, watch} from 'vue'
import {useRoute} from 'vue-router'
import MenuView from '@/components/MenuView.vue'
import MenuBar from '@/components/MenuBar.vue'
import ViewModeSwitch from '@/components/ViewModeSwitch.vue'
import CatalogCard from '@/components/CatalogCard.vue'
import CatalogProject from '@/components/CatalogProject.vue'
import CatalogFilters from '@/components/CatalogFilters.vue'
import {api} from '@/api'
import {providers, resourceIcons, resourceTypes, searchCatalog, type Option, type Project, type Source, type ResourceType} from '@/assets/zyneonstudios/scripts/search'

const route = useRoute()
const q = ref('')
const source = ref<Source>('combined')
const type = ref<ResourceType>('modpack')
const sort = ref('relevance')
const selectedVersions = ref<string[]>([])
const selectedLoaders = ref<string[]>([])
const selectedCategories = ref<string[]>([])
const selectedEnvironments = ref<string[]>([])
const filterText = ref('')
const categories = ref<Option[]>([])
const gameVersions = ref<{version:string;version_type:string}[]>([])
const filterError = ref('')
const versionError = ref('')
const results = ref<Project[]>([])
const warnings = ref<string[]>([])
const error = ref('')
const page = ref(0)
const more = ref(false)
const loading = ref(true)
const grid = ref(true)
const selected = ref<Project>()
const scroll = ref<HTMLElement>()
let controller: AbortController | undefined
let categoryController: AbortController | undefined
let timer: ReturnType<typeof setTimeout> | undefined
const loaderOptions = ['Fabric','Forge','NeoForge','Quilt'].map(label => ({value:label.toLowerCase(),label}))
const environmentOptions = ['client_only','client_and_server','server_only','dedicated_server_only','singleplayer_only'].map(value => ({value,label:value.replaceAll('_',' ')}))
const matches = (label:string) => label.toLowerCase().includes(filterText.value.trim().toLowerCase())
const releases = computed(() => versionOptions(true))
const snapshots = computed(() => versionOptions(false))
function versionOptions(stable:boolean) {
  return gameVersions.value.filter(v => (v.version_type === 'release') === stable && matches(v.version)).map(v => ({label:v.version,value:v.version}))
}

watch(() => route.query, params => {
  q.value = typeof params.q === 'string' ? params.q : ''
  source.value = Object.hasOwn(providers, String(params.source)) ? params.source as Source : 'combined'
  type.value = Object.hasOwn(resourceTypes, String(params.type)) ? params.type as ResourceType : 'modpack'
  if (source.value === 'nex') type.value = 'modpack'
  sort.value = ['downloads','updated'].includes(String(params.sort)) ? String(params.sort) : 'relevance'
  const queryList = (value:unknown) => (Array.isArray(value) ? value : [value]).filter((v): v is string => typeof v === 'string' && !!v)
  selectedVersions.value = queryList(params.versions).slice(0,4)
  selectedLoaders.value = queryList(params.loaders).filter(v=>loaderOptions.some(o=>o.value===v))
}, {immediate:true})

watch(source, value => {
  if (value === 'nex') { type.value = 'modpack'; sort.value = 'relevance' }
  selectedCategories.value = []
  selectedEnvironments.value = []
})
watch(type, value => {
  selectedCategories.value = []
  if (value !== 'mod' && value !== 'modpack') { selectedLoaders.value = []; selectedEnvironments.value = [] }
})

async function loadCategories() {
  categoryController?.abort()
  const current = new AbortController()
  categoryController = current
  categories.value = []
  filterError.value = ''
  try {
    const data = await api<Option[]>(`/api/catalog/categories?source=${source.value}&type=${type.value}`, {signal:current.signal})
    if (!current.signal.aborted) categories.value = data
  } catch(e) { if (!current.signal.aborted) filterError.value = (e as Error).message }
}
watch([source,type],loadCategories,{immediate:true})
async function loadVersions() {
  versionError.value = ''
  try { gameVersions.value = await api<typeof gameVersions.value>('/api/catalog/versions') }
  catch(e) { versionError.value = (e as Error).message }
}

async function load(append = false) {
  if (append && (loading.value || !more.value)) return
  clearTimeout(timer)
  controller?.abort()
  const current = new AbortController()
  controller = current
  loading.value = true
  error.value = ''
  const next = append ? page.value + 1 : 0
  try {
    const data = await searchCatalog({q:q.value.trim(),type:type.value,source:source.value,sort:sort.value,page:next,
      versions:selectedVersions.value,loaders:selectedLoaders.value,categories:selectedCategories.value,environments:selectedEnvironments.value}, current.signal)
    if (current.signal.aborted) return
    const existing = new Set(append ? results.value.map(p => p.source + '/' + p.id) : [])
    const items = data.items.filter(p => !existing.has(p.source + '/' + p.id))
    results.value = append ? [...results.value,...items] : items
    warnings.value = data.warnings
    more.value = data.more
    page.value = next
  } catch(e) { if (!current.signal.aborted) error.value = (e as Error).message }
  finally { if (!current.signal.aborted) loading.value = false }
}
watch([q,source,type,sort,selectedLoaders,selectedVersions,selectedCategories,selectedEnvironments], () => {
  clearTimeout(timer)
  controller?.abort()
  results.value = []; warnings.value = []; more.value = false; error.value = ''; loading.value = true
  scroll.value?.scrollTo(0,0)
  timer = setTimeout(() => { void load() },220)
}, {deep:true, immediate:true})
onMounted(loadVersions)
onBeforeUnmount(() => { clearTimeout(timer); controller?.abort(); categoryController?.abort() })
function reset() {
  selectedVersions.value = []; selectedLoaders.value = []; selectedCategories.value = []; selectedEnvironments.value = []; filterText.value = ''
}
const count = computed(() => selectedVersions.value.length+selectedLoaders.value.length+selectedCategories.value.length+selectedEnvironments.value.length)
</script>
<template>
  <div class="search-page h-full min-w-0">
    <MenuView>
      <template #menu="{ collapse, narrow }">
        <div class="flex h-full min-h-0 flex-col">
          <div class="flex gap-1 p-3 pb-1">
            <button type="button" aria-label="Collapse search filters" title="Collapse filters" @click="collapse">
              <i class="bi bi-arrow-bar-left"></i>
            </button>
            <RouterLink to="/discover" class="grow">
              <i class="bi bi-globe-europe-africa"></i> Discover
            </RouterLink>
          </div>
          <div class="min-h-0 grow overflow-y-auto px-3 pb-3">
            <nav aria-label="Resource type" class="my-2 grid gap-1">
              <button v-for="(label,id) in resourceTypes" :key="id"
                :aria-pressed="type === id" :class="{active:type === id}"
                :disabled="source === 'nex' && id !== 'modpack'" @click="type=id; if (narrow) collapse()">
                <i class="bi mr-1" :class="resourceIcons[id]"></i> {{ label }}
              </button>
            </nav>
            <div class="mt-2 border-t border-zinc-700 pt-2">
              <label class="section-label" for="find-filter">Filters</label>
              <input id="find-filter" v-model="filterText" type="text" placeholder="Find a filter…" class="mb-2 w-full text-sm">
              <label v-if="source!=='nex'" for="catalog-sort" class="section-label">{{ source==='combined' ? 'Sort within each source' : 'Sort by' }}</label>
              <select v-if="source!=='nex'" id="catalog-sort" v-model="sort" class="mb-2 w-full">
                <option value="relevance">Relevance</option>
                <option value="downloads">Downloads</option>
                <option value="updated">Recently updated</option>
              </select>
              <CatalogFilters title="Game versions" v-model="selectedVersions" :limit="4" :options="releases"/>
              <CatalogFilters title="Unstable versions" v-model="selectedVersions" :limit="4" :options="snapshots"/>
              <button v-if="versionError" @click="loadVersions" :title="versionError">Retry version filters</button>
              <CatalogFilters v-if="type==='mod' || type==='modpack'" title="Loaders" v-model="selectedLoaders" :options="loaderOptions.filter(o=>matches(o.label))" expanded/>
              <CatalogFilters title="Categories" v-model="selectedCategories" :options="categories.filter(o=>matches(o.label))" :limit="10"/>
              <button v-if="filterError" @click="loadCategories" :title="filterError">Retry categories</button>
              <CatalogFilters v-if="source==='modrinth' && (type==='mod' || type==='modpack')" title="Environments" v-model="selectedEnvironments" :options="environmentOptions.filter(o=>matches(o.label))"/>
              <button v-if="count" class="mt-1 w-full" @click="reset"><i class="bi bi-x-circle"></i> Clear filters ({{ count }})</button>
            </div>
          </div>
          <div class="border-t border-zinc-700 p-3 shadow-t">
            <label for="catalog-source" class="section-label">Search provider</label>
            <select id="catalog-source" v-model="source" class="w-full">
              <option v-for="(label,id) in providers" :key="id" :value="id">{{ label }}</option>
            </select>
            <button v-if="narrow" type="button" class="mt-1 w-full" @click="collapse">
              <i class="bi bi-check-lg"></i> Show results
            </button>
          </div>
        </div>
      </template>
      <template #content="{ collapsed }">
        <div class="h-full min-w-0 flex flex-col">
          <MenuBar :menu-disabled="collapsed" class="border-b zyn-bg-alt">
            <template #title>
              <ViewModeSwitch v-model="grid" />
            </template>
            <template #menu>
              <input class="query" type="search" aria-label="Search resources" v-model="q" placeholder="Search resources…" @keyup.enter="load()">
            </template>
          </MenuBar>
          <main ref="scroll" class="results-pane min-h-0 grow overflow-y-auto p-3">
            <header class="mb-3 flex flex-wrap items-baseline gap-x-2">
              <h1 class="text-xl font-bold">{{ resourceTypes[type] }}</h1>
              <span class="text-sm text-zinc-400">{{ providers[source] }}</span>
            </header>
            <p v-for="w in warnings" :key="w" role="status" class="notice">{{ w }} <button @click="load()">Refresh</button></p>
            <div :class="grid ? 'cards-grid' : 'grid gap-2'">
              <CatalogCard v-for="p in results" :key="p.source+p.id" :project="p" :compact="!grid" @select="selected=p"/>
            </div>
            <p v-if="error" role="alert" class="notice">{{ error }} <button @click="load(!!results.length)">Try again</button></p>
            <p v-else-if="loading" role="status" class="p-3 text-sm text-zinc-400">Searching…</p>
            <p v-else-if="!results.length && !warnings.length" class="p-3 text-sm text-zinc-400">No matching projects. Try another query or clear your filters.</p>
            <button v-if="more && !loading" class="mx-auto mt-3 block cursor-pointer rounded-md bg-zinc-700 px-4 py-2 text-sm hover:bg-zinc-600" @click="load(true)">Load more results</button>
          </main>
        </div>
      </template>
    </MenuView>
    <CatalogProject v-if="selected" :project="selected" :versions="selectedVersions" :loaders="selectedLoaders" @close="selected=undefined"/>
  </div>
</template>
<style scoped>
.section-label {
  display: block;
  margin-bottom: .3rem;
  color: var(--color-zinc-400);
  font-size: .7rem;
  font-weight: 700;
  letter-spacing: .045em;
  text-transform: uppercase;
}

.query {
  width: clamp(7rem, 19vw, 18rem);
  max-width: 100%;
}

.results-pane {
  background: linear-gradient(to bottom, transparent, var(--zyn-bg-alt));
}

.cards-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(14rem, 100%), 1fr));
  gap: 1rem;
}

.notice {
  padding: .6rem 0;
  color: var(--color-amber-200);
  font-size: .85rem;
}

.notice button {
  text-decoration: underline;
  cursor: pointer;
}
</style>
