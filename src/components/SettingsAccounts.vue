<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api } from '@/api'
import { openExternal } from '@/assets/zyneonstudios/scripts/shared'
import type { AccountList } from '@/assets/zyneonstudios/scripts/settings'

const profiles = ref<AccountList | null>(null)
const pending = ref('')
const error = ref('')

async function request(path = '', method = 'GET', message = 'Loading accounts…') {
  if (pending.value) return
  pending.value = message
  error.value = ''
  try {
    profiles.value = await api<AccountList>('/api/accounts' + path, { method })
  } catch (e) {
    error.value = e instanceof Error ? e.message : 'Account management is unavailable.'
  } finally {
    pending.value = ''
  }
}

onMounted(() => request())
</script>

<template>
  <div class="settings-section">
    <h2>Minecraft accounts</h2>
    <div v-if="profiles?.active" class="settings-profile">
      <i class="bi bi-person-circle" aria-hidden="true"></i>
      <div>
        <strong>{{ profiles.active.name }}</strong>
        <code>{{ profiles.active.uuid }}</code>
      </div>
      <div class="settings-actions">
        <button @click="openExternal('https://www.minecraft.net/msaprofile/mygames/editprofile')">Change name <i class="bi bi-box-arrow-up-right"></i></button>
        <button @click="openExternal('https://www.minecraft.net/msaprofile/mygames/editskin')">Change skin <i class="bi bi-box-arrow-up-right"></i></button>
      </div>
    </div>
    <p v-else-if="profiles" class="settings-hint">Sign in with the Microsoft account that owns Minecraft Java Edition to launch an instance.</p>
    <div v-for="account in profiles?.accounts" :key="account.uuid" class="setting-row">
      <span>{{ account.name }} <small v-if="profiles?.active?.uuid === account.uuid">Active account</small></span>
      <div class="settings-actions">
        <button v-if="profiles?.active?.uuid !== account.uuid" :disabled="!!pending"
                @click="request('/' + encodeURIComponent(account.uuid) + '/activate', 'POST', 'Switching account…')">Use account</button>
        <button :disabled="!!pending" @click="request('/' + encodeURIComponent(account.uuid), 'DELETE', 'Signing out…')">Sign out</button>
      </div>
    </div>
    <div class="settings-actions">
      <button class="settings-primary" :disabled="!!pending" @click="request('/login', 'POST', 'Waiting for Microsoft sign-in…')">
        <i class="bi bi-microsoft"></i> Sign in with Microsoft
      </button>
      <button v-if="error" :disabled="!!pending" @click="request()">Refresh accounts</button>
    </div>
    <p v-if="pending || profiles?.notice" role="status" class="settings-hint">{{ pending || profiles?.notice }}</p>
    <p v-if="error" class="settings-error" role="alert">{{ error }}</p>
  </div>
</template>
