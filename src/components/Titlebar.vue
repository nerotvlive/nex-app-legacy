<script setup lang="ts">
import {onMounted, ref} from "vue";
import '@/assets/zyneonstudios/styles/components/Titlebar.css';
import {getApplicationStatus} from "@/assets/zyneonstudios/scripts/types";

declare global {
  interface Window {
    startWindowDrag?: () => void;
    closeWindow?: () => void;
    toggleMaximizeWindow?: () => void;
    minimizeWindow?: () => void;
  }
}

const startDrag = () => {
  if (window.startWindowDrag) {
    window.startWindowDrag();
  }
};

const closeApp = () => {
  if (window.closeWindow) {
    window.closeWindow();
  }
};

const maximizeApp = () => {
  if (window.toggleMaximizeWindow) {
    window.toggleMaximizeWindow();
  }
};

const minimizeApp = () => {
  if (window.minimizeWindow) {
    window.minimizeWindow();
  }
};

const version = ref<string>("No backend");
const versionType = ref<string>('stable');
onMounted(async () => {
  const status = await getApplicationStatus();
  version.value = status.version.number;
  versionType.value = status.version.type;
});
</script>

<template>
  <div class="titlebar" @mousedown="startDrag">
    <div class="flex justify-between items-center">
      <span><strong class="ml-3">NEX</strong> App <span :class="versionType === 'stable' ? 'hidden' : ''">({{version}}-{{versionType}})</span></span>
      <div class="flex window-controls">
        <button aria-label="Minimize" title="Minimize" @click="minimizeApp()" @mousedown.stop>
          <i class="bi bi-dash-lg"></i>
        </button>
        <button aria-label="Maximize or restore" title="Maximize or restore" @click="maximizeApp()" @mousedown.stop>
          <i class="bi bi-app"></i>
        </button>
        <button class="close" aria-label="Close window" title="Close window" @click="closeApp" @mousedown.stop>
          <i class="bi bi-x-lg"></i>
        </button>
      </div>
    </div>
  </div>
</template>
