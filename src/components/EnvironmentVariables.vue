<script setup lang="ts">
import { computed, nextTick, ref, toRaw, watch } from 'vue'

const props = defineProps<{ modelValue: Record<string, string>; hideLegend?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [variables: Record<string, string>] }>()
let nextId = 0
let published: Record<string, string> | undefined
const rows = ref<{ id: number; name: string; value: string }[]>([])
const table = ref<HTMLElement>()

watch(() => props.modelValue, value => {
  if (value && toRaw(value) === published) return
  rows.value = Object.entries(value || {}).map(([name, value]) => ({ id: nextId++, name, value }))
}, { immediate: true })

const duplicateNames = computed(() => {
  const seen = new Set<string>()
  const duplicates = new Set<string>()
  for (const { name } of rows.value) {
    if (name && seen.has(name)) duplicates.add(name)
    seen.add(name)
  }
  return duplicates
})

function publish() {
  published = Object.fromEntries(rows.value.filter(row => row.name).map(row => [row.name, row.value]))
  emit('update:modelValue', published)
}

async function add() {
  const id = nextId++
  rows.value.push({ id, name: '', value: '' })
  await nextTick()
  table.value?.querySelector<HTMLInputElement>(`[data-row="${id}"]`)?.focus()
}

function remove(index: number) {
  rows.value.splice(index, 1)
  publish()
}
</script>

<template>
  <fieldset class="environment-editor" ref="table">
    <legend :class="{ 'sr-only': hideLegend }">Environment variables</legend>
    <div v-for="(row, index) in rows" :key="row.id" class="environment-row">
      <label>Name
        <input v-model="row.name" @input="publish" :data-row="row.id" required spellcheck="false"
               :pattern="duplicateNames.has(row.name) ? '(?!)' : '[^=]+'"
               :title="duplicateNames.has(row.name) ? 'Choose a unique name' : 'Variable names cannot contain an equals sign'">
      </label>
      <label>Value
        <textarea v-model="row.value" @input="publish" rows="1" spellcheck="false"></textarea>
      </label>
      <button type="button" class="environment-remove" @click="remove(index)" :aria-label="'Remove ' + (row.name || 'variable')">
        <i class="bi bi-x-lg" aria-hidden="true"></i>
      </button>
    </div>
    <p v-if="duplicateNames.size" role="alert">Each variable must have a unique name.</p>
    <button type="button" class="environment-add" @click="add"><i class="bi bi-plus-lg" aria-hidden="true"></i> Add variable</button>
  </fieldset>
</template>

<style scoped>
.environment-editor { min-width: 0; }
.environment-editor legend { font-weight: 600; margin-bottom: .35rem; }
.environment-row { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.4fr) auto; gap: .45rem; align-items: end; margin-bottom: .45rem; }
.environment-row label { font-size: .75rem; color: var(--color-zinc-400); min-width: 0; }
.environment-row input, .environment-row textarea { display: block; width: 100%; color: white; background: var(--zyn-bg); border: 1px solid var(--color-zinc-700); border-radius: var(--radius-md); padding: .35rem .5rem; font: .8rem/1.4 var(--mono); user-select: text; }
.environment-row textarea { resize: vertical; }
.environment-editor button { cursor: pointer; font-size: .8rem; color: white; background: var(--zyn-bg-item); border-radius: var(--radius-md); padding: .35rem .55rem; }
.environment-editor button:hover { background: var(--zyn-bg-item-accent); }
.environment-editor p { color: var(--color-red-300); font-size: .75rem; }
</style>
