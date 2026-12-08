<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '@/api'
import MenuView from '@/components/MenuView.vue'
import MenuBar from '@/components/MenuBar.vue'
import EnvironmentVariables from '@/components/EnvironmentVariables.vue'
import SettingsAccounts from '@/components/SettingsAccounts.vue'
import { appearance, defaultAppearance, type DesktopSettings, type GeneralSettings, type GameSettings } from '@/assets/zyneonstudios/scripts/settings'
import '@/assets/zyneonstudios/styles/pages/Settings.css'

const sections = [
  { id: 'general', name: 'General', icon: 'sliders', group: 'Launcher' },
  { id: 'appearance', name: 'Appearance', icon: 'palette', group: 'Launcher' },
  { id: 'accounts', name: 'Accounts', icon: 'person-circle', group: 'Launcher' },
  { id: 'game', name: 'Launch defaults', icon: 'controller', group: 'Minecraft' },
  { id: 'java', name: 'Java runtimes', icon: 'cup-hot', group: 'Minecraft' },
]
const route = useRoute()
const activeSection = computed(() => sections.find(item => item.id === route.query.section) ?? sections[0])
const section = computed(() => activeSection.value.id)
const settings = ref<DesktopSettings | null>(null)
const general = ref<GeneralSettings | null>(null)
const game = ref<GameSettings | null>(null)
const startPage = ref(localStorage.getItem('nexapp.legacy.startPage') || 'dashboard')
const pending = ref('')
const error = ref('')
const success = ref('')
const colors = ['#753ffe', '#2979ff', '#178763', '#b74949', '#ad7909']
const generalChanged = computed(() => JSON.stringify(general.value) !== JSON.stringify(settings.value?.general))
const gameChanged = computed(() => JSON.stringify(game.value) !== JSON.stringify(settings.value?.game))

function argumentsField(key: 'jvmArgs' | 'envArgs') {
  return computed({
    get: () => game.value?.[key].join('\n') ?? '',
    set: (lines: string) => { if (game.value) game.value[key] = lines ? lines.split('\n') : [] },
  })
}
const jvmArgs = argumentsField('jvmArgs')
const envArgs = argumentsField('envArgs')

function saveGame() {
  if (!game.value) return
  const { jvmArgs, envArgs } = game.value
  void update('/game', 'PUT', { ...game.value, jvmArgs: jvmArgs.filter(Boolean), envArgs: envArgs.filter(Boolean) }, 'Saving settings…')
}

async function update(path = '', method = 'GET', body?: unknown, label = 'Loading settings…') {
  if (pending.value) return
  pending.value = label
  error.value = ''
  success.value = ''
  try {
    const updated = await api<DesktopSettings>('/api/settings' + path, { method, body: body === undefined ? undefined : JSON.stringify(body) })
    if (!general.value || path === '/general') general.value = { ...updated.general }
    if (!game.value || path === '/game') game.value = { ...updated.game }
    if (updated.startPage) startPage.value = updated.startPage
    settings.value = updated
    if (method === 'PUT') success.value = 'Settings saved.'
    if (path.endsWith('/install')) success.value = 'Java installed.'
  } catch (e) {
    error.value = e instanceof Error ? e.message : 'Could not load settings.'
  } finally { pending.value = '' }
}

function folder(target: string, action: 'choose' | 'reset') {
  return update('/folders/' + target + '/' + action, 'POST', undefined, action === 'choose' ? 'Choose a folder in the native dialog…' : 'Restoring default folder…')
}

async function openFolder(target: string) {
  error.value = ''
  try { await api('/api/settings/folders/' + target + '/open', { method: 'POST' }) }
  catch (e) { error.value = e instanceof Error ? e.message : 'Could not open folder.' }
}

async function saveStartPage() {
  error.value = ''
  pending.value = 'Saving start page…'
  try {
    const saved = await api<{ page: string }>('/api/settings/start-page', { method: 'PUT', body: JSON.stringify({ page: startPage.value }) })
    localStorage.setItem('nexapp.legacy.startPage', saved.page)
    if (settings.value) settings.value.startPage = saved.page
    success.value = 'Start page saved.'
  } catch (e) {
    startPage.value = settings.value?.startPage || localStorage.getItem('nexapp.legacy.startPage') || 'dashboard'
    error.value = e instanceof Error ? e.message : 'Could not save start page.'
  } finally { pending.value = '' }
}

onMounted(() => update())
</script>

<template>
  <MenuView class="settings-page">
    <template #menu="{ collapse, narrow }">
      <nav aria-label="Settings categories" class="settings-nav p-3">
        <div class="flex items-center gap-2">
          <button type="button" aria-label="Hide sidebar" title="Hide sidebar" @click="collapse"><i class="bi bi-arrow-bar-left" aria-hidden="true"></i></button>
          <h1 class="font-semibold">Settings</h1>
        </div>
        <div v-for="group in ['Launcher', 'Minecraft']" :key="group" class="flex flex-col gap-1">
          <h2 class="mt-3 mb-1 text-xs uppercase tracking-wider font-semibold text-zinc-400">{{ group }}</h2>
          <RouterLink v-for="tab in sections.filter(item => item.group === group)" :key="tab.id" custom
                      :to="{ path: '/settings', query: { section: tab.id } }" v-slot="{ href, navigate }">
            <a :href="href" :aria-current="section === tab.id ? 'page' : undefined" :class="{ active: section === tab.id }"
               class="flex items-center gap-2" @click="navigate($event); if (narrow) collapse()">
              <i class="bi" :class="'bi-' + tab.icon" aria-hidden="true"></i>{{ tab.name }}
            </a>
          </RouterLink>
        </div>
      </nav>
    </template>
    <template #content="{ collapsed }">
      <div class="settings-workspace">
        <MenuBar :menu-disabled="collapsed" :title="activeSection.name">
          <template #menu>
            <button v-if="section === 'appearance'" type="button" @click="Object.assign(appearance, defaultAppearance)"><i class="bi bi-arrow-counterclockwise"></i> Restore defaults</button>
            <button v-if="section === 'general' && general" form="launcher-preferences" :disabled="!!pending || !generalChanged || !(general.nex || general.modrinth || general.curseforge)"><i class="bi bi-check-lg"></i> Save settings</button>
            <button v-if="section === 'game' && game" form="game-defaults" :disabled="!!pending || !gameChanged"><i class="bi bi-check-lg"></i> Save defaults</button>
          </template>
        </MenuBar>
        <main>
          <section v-if="section === 'appearance'" class="settings-section">
            <h2>Display preferences</h2>
            <div class="setting-row">
              <label for="accent">Accent color</label>
              <div class="swatches">
                <button v-for="color in colors" :key="color" type="button" :aria-label="'Use ' + color" :aria-pressed="appearance.accent === color"
                        :style="{ background: color }" @click="appearance.accent = color"><i v-if="appearance.accent === color" class="bi bi-check"></i></button>
                <input id="accent" type="color" v-model="appearance.accent" title="Custom accent color">
              </div>
            </div>
            <label class="setting-row">Animations<input type="checkbox" role="switch" v-model="appearance.animations"></label>
            <label class="setting-row">Interface size<span class="settings-range">
              <input type="range" min="75" max="150" step="5" v-model.number="appearance.scale"><output>{{ appearance.scale }}%</output>
            </span></label>
            <label class="setting-row">Corner radius<span class="settings-range">
              <input type="range" min="0" max="200" step="10" v-model.number="appearance.radius"><output>{{ appearance.radius }}%</output>
            </span></label>
          </section>
          <SettingsAccounts v-else-if="section === 'accounts'" />
          <template v-else>
            <p v-if="error" class="settings-error" role="alert">{{ error }} <button v-if="!settings" @click="update()">Retry</button></p>
            <p v-if="pending || success" role="status" class="settings-hint">{{ pending || success }}</p>
            <form v-if="section === 'general' && general" id="launcher-preferences" class="settings-section" @submit.prevent="update('/general', 'PUT', general, 'Saving settings…')">
              <h2>Application</h2>
              <label class="setting-row">Start page
                <select v-model="startPage" :disabled="!!pending" @change="saveStartPage"><option value="dashboard">Dashboard</option><option value="discover">Discover</option><option value="library">Library</option><option value="search">Search</option><option value="downloads">Downloads</option><option value="settings">Settings</option></select>
              </label>
              <label class="setting-row">Minimize the app when Minecraft starts<input v-model="general.minimizeOnLaunch" type="checkbox" role="switch"></label>
              <label class="setting-row">Discord Rich Presence<input v-model="general.discordPresence" type="checkbox" role="switch"></label>
              <label class="setting-row"><span>Use fallback window<small>Uses the bundled Chromium renderer after restarting the app.</small></span><input v-model="general.fallbackWindow" type="checkbox" role="switch"></label>
              <h2>Combined search</h2>
              <label class="setting-row">NEX<input type="checkbox" v-model="general.nex"></label>
              <label class="setting-row">Modrinth<input type="checkbox" v-model="general.modrinth"></label>
              <label class="setting-row">CurseForge<input type="checkbox" v-model="general.curseforge"></label>
              <p v-if="!general.nex && !general.modrinth && !general.curseforge" class="settings-hint">Choose at least one search provider.</p>
            </form>
            <template v-if="section === 'game' && game && settings">
              <div class="settings-section">
                <h2>Instance folder</h2>
                <p class="settings-hint">New instances are installed here.</p>
                <code>{{ settings.instancePath }}</code>
                <div class="settings-actions"><button :disabled="!!pending" @click="folder('instances', 'choose')"><i class="bi bi-folder2-open"></i> Choose folder</button>
                  <button :disabled="!!pending" @click="openFolder('instances')">Open</button><button :disabled="!!pending" @click="folder('instances', 'reset')">Restore default</button></div>
              </div>
              <form id="game-defaults" class="settings-section" @submit.prevent="saveGame">
                <h2>Default launch settings</h2>
                <label class="setting-row">Launch in fullscreen<input v-model="game.fullscreen" type="checkbox" role="switch"></label>
                <label class="setting-row">Window width (px)<input type="number" min="1" max="32768" required v-model.number="game.width"></label>
                <label class="setting-row">Window height (px)<input type="number" min="1" max="32768" required v-model.number="game.height"></label>
                <label class="setting-row"><span>Memory (MiB)<small>{{ settings.maxMemory.toLocaleString() }} MiB installed</small></span>
                  <input type="number" min="1024" :max="settings.maxMemory" required v-model.number="game.memory"></label>
                <label class="setting-row">Java runtime
                  <select v-model="game.javaVersion"><option value="auto">Automatic for Minecraft version</option>
                    <option v-for="runtime in settings.runtimes" :key="runtime.version" :value="runtime.version">Java {{ runtime.version }}</option>
                  </select>
                </label>
                <label class="setting-row"><span>Java arguments<small>One JVM argument per line</small></span><textarea rows="3" spellcheck="false" v-model="jvmArgs" /></label>
                <label class="setting-row"><span>Minecraft arguments<small>One game argument per line</small></span><textarea rows="3" spellcheck="false" v-model="envArgs" /></label>
                <EnvironmentVariables v-model="game.environment" class="settings-environment" />
              </form>
            </template>
            <div v-if="section === 'java' && settings" class="settings-section">
              <h2>Configured installations</h2>
              <article v-for="runtime in settings.runtimes" :key="runtime.version" class="runtime-card">
                <header><h3>Java {{ runtime.version }}</h3>
                  <span :class="{ ready: runtime.installedVersion === runtime.version }">{{ runtime.installedVersion === runtime.version ? 'Installed' : runtime.installedVersion ? 'Found Java ' + runtime.installedVersion : 'Missing' }}</span>
                </header>
                <code>{{ runtime.path }}</code>
                <div class="settings-actions">
                  <button v-if="runtime.managed" :disabled="!!pending" @click="update('/java/' + runtime.version + '/install', 'POST', undefined, 'Installing Java ' + runtime.version + '…')">
                    <i class="bi bi-download"></i> {{ runtime.installedVersion ? 'Reinstall' : 'Install Java ' + runtime.version }}</button>
                  <button :disabled="!!pending" @click="folder('java-' + runtime.version, 'choose')">Choose installed JDK</button>
                  <button v-if="runtime.installedVersion" :disabled="!!pending" @click="openFolder('java-' + runtime.version)">Open</button>
                  <button v-if="!runtime.managed" :disabled="!!pending" @click="folder('java-' + runtime.version, 'reset')">Use managed folder</button>
                </div>
              </article>
            </div>
          </template>
        </main>
      </div>
    </template>
  </MenuView>
</template>
