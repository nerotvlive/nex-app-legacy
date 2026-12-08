import { api } from '@/api'

export const providers = { combined: 'Combined Search', nex: 'NEX', modrinth: 'Modrinth', curseforge: 'CurseForge' } as const
export const resourceTypes = { modpack: 'Modpacks', mod: 'Mods', resourcepack: 'Resource packs', shader: 'Shaders' } as const
export type Source = keyof typeof providers
export type ResourceType = keyof typeof resourceTypes
export const resourceIcons: Record<ResourceType, string> = {
  modpack: 'bi-box-seam',
  mod: 'bi-puzzle',
  resourcepack: 'bi-bricks',
  shader: 'bi-brightness-high'
}
export interface Project {
  source: Exclude<Source, 'combined'>
  type: ResourceType
  id: string
  title: string
  author: string
  summary: string
  url?: string
  icon?: string
  downloads?: number
  tags: string[]
}
export interface Results { items: Project[]; more: boolean; warnings: string[] }
export interface Option { value: string; label: string }
export interface Release { id: string; name: string; games: string[]; loaders: string[]; dependencies: { id: string; url: string }[] }
export interface Query {
  q?: string; source?: Source; type?: ResourceType; sort?: string; page?: number; limit?: number
  loaders?: string[]; categories?: string[]; versions?: string[]; environments?: string[]
}
export function searchCatalog(query: Query, signal?: AbortSignal) {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query)) {
    if (Array.isArray(value)) value.forEach(v => params.append(key, v))
    else if (value !== undefined) params.set(key, String(value))
  }
  return api<Results>(`/api/catalog/search?${params}`, { signal })
}
