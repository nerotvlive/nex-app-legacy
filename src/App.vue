<script setup lang="ts">
import Menu from "@/components/Menu.vue";
import Titlebar from "@/components/Titlebar.vue";
import {useGlobalGamepadNavigation} from "@/assets/zyneonstudios/scripts/gamepad";
useGlobalGamepadNavigation()
const nativeChrome = typeof window.startWindowDrag === 'function'
</script>

<template>
  <div class="h-full w-full flex flex-col">
    <Titlebar v-if="nativeChrome" id="nexapp-titlebar" />
    <div class="grow overflow-hidden flex">
      <Menu class="overflow-y-auto" />
      <div id="nexapp-content" class="min-w-0 grow zyn-bg border-l border-t content relative overflow-hidden rounded-tl-2xl">
        <router-view class="" />
      </div>
    </div>
  </div>
</template>
