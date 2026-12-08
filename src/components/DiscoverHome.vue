<script setup lang="ts">
import {computed, onBeforeUnmount, onMounted, ref} from 'vue'
import {useRoute, useRouter} from 'vue-router'
import MenuBar from '@/components/MenuBar.vue'
import CatalogCard from '@/components/CatalogCard.vue'
import CatalogProject from '@/components/CatalogProject.vue'
import CatalogArtwork from '@/components/CatalogArtwork.vue'
import {providers, resourceIcons, resourceTypes, searchCatalog, type ResourceType, type Project} from '@/assets/zyneonstudios/scripts/search'

const router = useRouter()
const route = useRoute()
const q = ref('')
const sectionTypes:ResourceType[] = ['modpack','mod','resourcepack','shader']
type Shelf = {items:Project[]; loading:boolean; message:string}
const shelves = ref<Record<string,Shelf>>({})
const selected = ref<Project>()
const featured = computed(() => shelves.value.modpack?.items[0])
const controller = new AbortController()

async function load(type:ResourceType) {
  shelves.value[type] = {items:[],loading:true,message:''}
  try {
    const data = await searchCatalog({type,source:'combined',sort:type==='modpack'?'relevance':'downloads',limit:4},controller.signal)
    shelves.value[type] = {items:data.items,loading:false,message:data.warnings.join(' ')}
  } catch(e) { if (!controller.signal.aborted) shelves.value[type] = {items:[],loading:false,message:(e as Error).message} }
}
function browse(type:ResourceType='modpack') { void router.push({path:'/search',query:{type,q:q.value.trim() || undefined}}) }
onMounted(() => {
  if (route.query.search === 'true' || typeof route.query.q === 'string') {
    void router.replace({path:'/search',query:{...route.query,search:undefined}})
    return
  }
  sectionTypes.forEach(t=>{ void load(t) })
})
onBeforeUnmount(()=>controller.abort())
</script>
<template>
  <div class="discover">
    <MenuBar title="Discover" class="zyn-bg-alt border-b">
      <template #menu>
        <form role="search" @submit.prevent="browse()">
          <input type="search" v-model="q" placeholder="Search resources…" aria-label="Search resources">
          <button type="submit" class="icon-button" aria-label="Search"><i class="bi bi-search"></i></button>
        </form>
      </template>
    </MenuBar>
    <main>
      <section v-if="featured" class="feature">
        <div><small>{{ providers[featured.source] }} · Modpack</small><h1>{{ featured.title }}</h1><p>{{ featured.summary }}</p>
          <button @click="selected=featured">View modpack <i class="bi bi-arrow-up-right"></i></button>
        </div>
        <CatalogArtwork :project="featured" class="feature-art" />
      </section>
      <nav aria-label="Browse by resource type"><button v-for="(label,id) in resourceTypes" :key="id" @click="browse(id)"><i class="bi" :class="resourceIcons[id]"></i>{{ label }}<i class="bi bi-chevron-right ml-auto"></i></button></nav>
      <section v-for="t in sectionTypes" :key="t" class="shelf">
        <header><h2>{{ resourceTypes[t] }}</h2><button @click="browse(t)">Browse all <i class="bi bi-arrow-right"></i></button></header>
        <div class="cards"><CatalogCard v-for="project in shelves[t]?.items.filter(p => p !== featured).slice(0,4)" :key="project.source+project.id" :project="project" @select="selected=project"/></div>
        <p v-if="shelves[t]?.loading" role="status">Loading {{ resourceTypes[t].toLowerCase() }}…</p>
        <p v-else-if="shelves[t]?.message" role="status">{{ shelves[t].message }} <button @click="load(t)">Refresh</button></p>
        <p v-else-if="!shelves[t]?.items.length">No projects available.</p>
      </section>
    </main>
    <CatalogProject v-if="selected" :project="selected" @close="selected=undefined"/>
  </div>
</template>
<style scoped>
.discover {
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--zyn-bg);
}

.discover form {
  display: flex;
  align-items: center;
  gap: .25rem;
  font-size: .8rem;
}

.discover form input {
  width: clamp(7rem, 19vw, 18rem);
  max-width: 100%;
}

.discover main {
  overflow-y: auto;
  flex: 1;
  padding: .75rem .75rem 2rem;
  background: linear-gradient(to bottom, transparent, var(--zyn-bg-alt));
}

.feature {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: clamp(.7rem, 3vw, 2rem);
  padding: clamp(1rem, 3vw, 2rem);
  background: linear-gradient(110deg, var(--zyn-bg-alt), var(--zyn-bg-item));
  border: 1px solid var(--color-zinc-700);
  border-radius: .5rem;
  overflow: hidden;
}

.feature div {
  min-width: 0;
}

.feature small {
  font-size: .77rem;
  letter-spacing: .04em;
  color: var(--color-zinc-300);
}

.feature h1 {
  font-size: clamp(1.6rem,3.8vw,3rem);
  line-height: 1.08;
  font-weight: 750;
  margin: .4rem 0;
}

.feature p {
  color: var(--color-zinc-300);
  font-size: .9rem;
  max-width: 40rem;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.feature-art {
  width: clamp(4rem,11vw,9rem);
  font-size: 2rem;
  border-radius: .55rem;
  box-shadow: 0 1rem 2rem #100d1644;
}

.feature button {
  background: var(--color-blue-600);
  color: white;
  border-radius: .45rem;
  padding: .45rem .85rem;
  margin-top: 1rem;
  font-weight: 650;
  font-size: .84rem;
  cursor: pointer;
}

.feature button:hover {
  background: var(--color-blue-500);
}

nav,.cards {
  display: grid;
  grid-template-columns: repeat(auto-fit,minmax(min(10rem,100%),1fr));
  gap: .6rem;
}

nav {
  margin: 1rem 0 1.65rem;
}

nav button {
  display: flex;
  align-items: center;
  gap: .6rem;
  background: var(--zyn-bg-alt);
  border: 1px solid var(--color-zinc-700);
  border-radius: .5rem;
  padding: .65rem .75rem;
  font-weight: 600;
  font-size: .83rem;
  cursor: pointer;
}

nav button:hover {
  background: var(--zyn-bg-item);
}

nav button i {
  color: var(--color-zinc-300);
}

.shelf {
  margin-top: 1.3rem;
}

.shelf header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: .6rem;
}

.shelf h2 {
  font-size: 1.2rem;
  font-weight: 700;
}

.shelf header button,.shelf p {
  color: var(--color-zinc-300);
  font-size: .8rem;
}

.shelf button {
  cursor: pointer;
}

.shelf p button {
  text-decoration: underline;
}

.cards {
  grid-template-columns: repeat(auto-fit,minmax(min(12rem,100%),1fr));
}

@media (min-width:1250px) {
  .cards {
    grid-template-columns: repeat(4,minmax(0,1fr));
  }
}
</style>
