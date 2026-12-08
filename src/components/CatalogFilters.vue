<script setup lang="ts">
import type { Option } from '@/assets/zyneonstudios/scripts/search'
defineProps<{ title: string; options: Option[]; limit?: number; expanded?: boolean }>()
const selected = defineModel<string[]>({ required: true })
</script>
<template>
  <details v-if="options.length" :open="expanded" class="filter-group">
    <summary>
      <span>{{ title }}</span>
      <small v-if="options.some(o => selected.includes(o.value))">{{ options.filter(o => selected.includes(o.value)).length }}</small>
      <i class="bi bi-chevron-down" aria-hidden="true"></i>
    </summary>
    <div><label v-for="o in options" :key="o.value">
      <span>{{ o.label }}</span>
      <input type="checkbox" v-model="selected" :value="o.value" :disabled="!!limit && selected.length >= limit && !selected.includes(o.value)">
    </label></div>
  </details>
</template>
<style scoped>
.filter-group {
  background: var(--zyn-bg-item-alt);
  border-radius: .4rem;
  margin-bottom: .3rem;
}

.filter-group summary {
  display: flex;
  align-items: center;
  gap: .4rem;
  list-style: none;
  padding: .45rem .6rem;
  cursor: pointer;
  font-size: .8rem;
  font-weight: 600;
}

.filter-group summary::-webkit-details-marker {
  display: none;
}

.filter-group summary > i {
  margin-left: auto;
  color: var(--color-zinc-400);
}

.filter-group[open] summary > i {
  transform: rotate(180deg);
}

.filter-group small {
  color: var(--color-zinc-200);
}

.filter-group div {
  padding: 0 .4rem .3rem;
  max-height: 12rem;
  overflow: auto;
}

.filter-group label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: .35rem;
  background: #0002;
  border-radius: .3rem;
  margin-bottom: .13rem;
  padding: .2rem .4rem;
  cursor: pointer;
  font-size: .78rem;
  text-transform: capitalize;
}

.filter-group label span {
  overflow: hidden;
  text-overflow: ellipsis;
}

.filter-group input {
  accent-color: var(--zyn-acc);
}
</style>
