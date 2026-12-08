<script setup lang="ts">
import { ref, watch } from 'vue'
import { resourceIcons, type Project } from '@/assets/zyneonstudios/scripts/search'
import nexIcon from '@/assets/zyneonstudios/images/icon.png'

const props = defineProps<{ project: Project; lazy?: boolean }>()
const failed = ref(false)
watch(() => props.project.icon, () => { failed.value = false })
</script>

<template>
  <span class="artwork" aria-hidden="true">
    <img v-if="project.icon && !failed" :src="project.icon" alt=""
         :loading="lazy ? 'lazy' : 'eager'" @error="failed = true">
    <img v-else-if="project.source === 'nex'" :src="nexIcon" alt="">
    <i v-else class="bi" :class="resourceIcons[project.type]"></i>
  </span>
</template>

<style scoped>
.artwork {
  display: grid;
  place-items: center;
  aspect-ratio: 1;
  flex: none;
  overflow: hidden;
  background: var(--zyn-bg-item);
  color: var(--color-zinc-300);
}
.artwork img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}
</style>
