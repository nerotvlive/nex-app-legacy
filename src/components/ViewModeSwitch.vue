<script setup lang="ts">
const grid = defineModel<boolean>({ required: true })
</script>

<template>
  <div class="flex items-center gap-1" role="group" aria-label="View mode">
    <button type="button" class="icon-button" aria-label="Grid view" title="Grid view" :aria-pressed="grid" @click="grid = true">
      <i class="bi bi-grid-fill" aria-hidden="true" />
    </button>
    <button type="button" class="icon-button" aria-label="List view" title="List view" :aria-pressed="!grid" @click="grid = false">
      <i class="bi bi-list-ul" aria-hidden="true" />
    </button>
  </div>
</template>
