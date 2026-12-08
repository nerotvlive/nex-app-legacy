<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, useId } from 'vue'
import '@/assets/zyneonstudios/styles/components/MenuView.css'

const compact = window.matchMedia('(max-width: 760px)')
const narrow = ref(compact.matches)
const collapsed = defineModel<boolean>('collapsed', { default: () => window.matchMedia('(max-width: 760px)').matches })
const panel = ref<HTMLElement>()
const opener = ref<HTMLButtonElement>()
const menuId = useId()

function layoutChanged(event: MediaQueryListEvent) {
  narrow.value = event.matches
  collapsed.value = event.matches
}

function collapse() {
  collapsed.value = true
  nextTick(() => opener.value?.focus())
}

function open() {
  collapsed.value = false
  nextTick(() => panel.value?.querySelector<HTMLElement>('button:not(:disabled), a[href], input')?.focus())
}

onMounted(() => compact.addEventListener('change', layoutChanged))
onUnmounted(() => compact.removeEventListener('change', layoutChanged))
</script>

<template>
  <div class="menuview flex">
    <aside ref="panel" :id="menuId" class="menu flex flex-col" :class="{ disabled: collapsed }" :inert="collapsed" @keydown.esc="collapse">
      <slot name="menu" :collapse="collapse" :narrow="narrow" />
    </aside>
    <div v-if="narrow && !collapsed" class="menu-backdrop" aria-hidden="true" @click="collapse" />
    <div class="content grow" :inert="narrow && !collapsed">
      <button v-if="collapsed" ref="opener" type="button" class="menu-opener" aria-label="Show sidebar" title="Show sidebar"
              :aria-expanded="false" :aria-controls="menuId" @click="open">
        <i class="bi bi-arrow-bar-right" aria-hidden="true" />
      </button>
      <slot name="content" :collapsed="collapsed" />
    </div>
  </div>
</template>
