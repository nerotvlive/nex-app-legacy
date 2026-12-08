import { reactive, watch } from 'vue'
import '@/assets/zyneonstudios/styles/appearance.css'

export interface GeneralSettings {
  minimizeOnLaunch: boolean
  discordPresence: boolean
  fallbackWindow: boolean
  nex: boolean
  modrinth: boolean
  curseforge: boolean
}

export interface GameSettings {
  fullscreen: boolean
  width: number
  height: number
  memory: number
  jvmArgs: string[]
  envArgs: string[]
  environment: Record<string, string>
  javaVersion: string
}

export interface DesktopSettings {
  startPage: string | null
  general: GeneralSettings
  game: GameSettings
  instancePath: string
  maxMemory: number
  runtimes: { version: string; path: string; installedVersion: string | null; managed: boolean }[]
}

export interface Account { uuid: string; name: string }
export interface AccountList { active: Account | null; accounts: Account[]; notice: string | null }

const key = 'nexapp.legacy.appearance'
export const defaultAppearance = { accent: '#753ffe', animations: true, scale: 100, radius: 100 }
export const appearance = reactive({ ...defaultAppearance })

export function initializeAppearance() {
  try {
    const saved = JSON.parse(localStorage.getItem(key) || '{}')
    if (/^#[0-9a-f]{6}$/i.test(saved.accent)) appearance.accent = saved.accent
    if (typeof saved.animations === 'boolean') appearance.animations = saved.animations
    if (typeof saved.scale === 'number' && saved.scale >= 75 && saved.scale <= 150) appearance.scale = saved.scale
    if (typeof saved.radius === 'number' && saved.radius >= 0 && saved.radius <= 200) appearance.radius = saved.radius
  } catch { /* Start with the default palette if stored preferences are unavailable. */ }

  watch(appearance, () => {
    const root = document.documentElement
    root.classList.toggle('reduce-motion', !appearance.animations)
    if (appearance.accent === defaultAppearance.accent) {
      for (const name of ['--zyn-acc', '--zyn-acc-alt', '--zyn-acc-item', '--zyn-acc-item-alt', '--zyn-acc-item-accent']) root.style.removeProperty(name)
    } else {
      root.style.setProperty('--zyn-acc', appearance.accent)
      for (const [name, mix] of [['alt', 16], ['item', 8], ['item-alt', 16], ['item-accent', 25]] as const) {
        root.style.setProperty('--zyn-acc-' + name, `color-mix(in srgb, ${appearance.accent}, white ${mix}%)`)
      }
    }
    root.style.setProperty('--display-scale', String(appearance.scale / 100))
    for (const [size, rem] of Object.entries({ sm: .25, md: .375, lg: .5, xl: .75, '2xl': 1 })) {
      root.style.setProperty('--radius-' + size, `${rem * appearance.radius / 100}rem`)
    }
    try { localStorage.setItem(key, JSON.stringify(appearance)) } catch { /* Current window still uses the selected appearance. */ }
  }, { immediate: true })
}
