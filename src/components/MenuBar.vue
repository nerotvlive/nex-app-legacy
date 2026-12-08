<script setup lang="ts">
import '@/assets/zyneonstudios/styles/components/MenuBar.css'

defineProps<{ menuDisabled?: boolean; title?: string }>()
</script>

<template>
  <header class="menubar" :class="{ 'has-menu-opener': menuDisabled }">
    <div class="menubar-title">
      <slot name="title"><strong :title="title">{{ title }}</strong></slot>
    </div>
    <div v-if="$slots.menu" class="menubar-actions"><slot name="menu" /></div>
  </header>
</template>
