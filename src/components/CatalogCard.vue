<script setup lang="ts">
import {providers, type Project} from '@/assets/zyneonstudios/scripts/search'
import CatalogArtwork from '@/components/CatalogArtwork.vue'

defineProps<{ project: Project; compact?: boolean }>()
defineEmits<{ select: [] }>()
const numbers = new Intl.NumberFormat(undefined, {notation: 'compact'})
</script>

<template>
  <button type="button" class="catalog-card group" :class="{ compact }" @click="$emit('select')"
    :aria-label="`View ${project.title} on ${providers[project.source]}`">
    <CatalogArtwork :project="project" class="art" lazy />
    <span class="source">{{ providers[project.source] }}</span>
    <span class="copy">
      <strong class="name">{{ project.title }}</strong>
      <span v-if="project.author" class="author">{{ project.author }}</span>
      <span class="summary">{{ project.summary }}</span>
    </span>
    <span class="actions">
      <span v-if="project.downloads != null" class="downloads"><i class="bi bi-download"></i> {{ numbers.format(project.downloads) }}</span>
      <span class="view">View project <i class="bi bi-chevron-right"></i></span>
    </span>
  </button>
</template>

<style scoped>
.catalog-card {
  position: relative;
  display: grid;
  grid-template: auto 1fr auto / auto 1fr;
  align-content: start;
  align-items: start;
  gap: .75rem;
  min-width: 0;
  padding: 1rem;
  border: 1px solid var(--color-zinc-700);
  border-radius: .5rem;
  background: color-mix(in srgb, var(--color-zinc-600) 25%, transparent);
  color: white;
  text-align: left;
  box-shadow: 0 .25rem .7rem #0003;
  cursor: pointer;
  transition: background .15s, border-color .15s;
}

.catalog-card:hover, .catalog-card:focus-visible {
  border-color: var(--color-zinc-600);
  background: color-mix(in srgb, var(--color-zinc-500) 25%, transparent);
}

.art {
  width: 3rem;
  border-radius: .4rem;
}

.source {
  justify-self: end;
  padding: .18rem .55rem;
  border-radius: .45rem;
  background: var(--zyn-bg-alt);
  color: var(--color-zinc-300);
  font-size: .73rem;
}

.copy {
  display: flex;
  grid-column: 1 / -1;
  flex-direction: column;
  min-width: 0;
}

.name {
  font-size: 1rem;
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.author, .downloads {
  color: var(--color-zinc-400);
  font-size: .75rem;
}

.author {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.summary {
  display: -webkit-box;
  overflow: hidden;
  margin-top: .5rem;
  color: var(--color-zinc-300);
  font-size: .85rem;
  line-height: 1.4;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.actions {
  display: flex;
  grid-column: 1 / -1;
  align-items: center;
  gap: .4rem;
  border-top: 1px solid var(--color-zinc-700);
  padding-top: .65rem;
}

.view {
  margin-left: auto;
  color: var(--color-zinc-200);
  font-size: .78rem;
  font-weight: 600;
}

.compact {
  grid-template: auto auto / auto minmax(0, 1fr) auto;
  align-items: center;
  column-gap: .85rem;
  row-gap: .15rem;
  padding: .65rem .85rem;
}

.compact .art {
  grid-area: 1 / 1 / 3;
  width: 2.5rem;
}

.compact .copy {
  grid-area: 1 / 2 / 3;
}

.compact .source {
  grid-area: 1 / 3;
}

.compact .summary {
  margin-top: .1rem;
  -webkit-line-clamp: 1;
}

.compact .actions {
  grid-area: 2 / 3;
  justify-content: flex-end;
  padding: 0;
  border: 0;
}

.compact .view {
  display: none;
}

@media (max-width: 520px) {
  .compact {
    grid-template-columns: auto minmax(0, 1fr);
  }
  .compact .source {
    grid-area: 3 / 2;
    justify-self: start;
  }
  .compact .actions {
    display: none;
  }
}
</style>
