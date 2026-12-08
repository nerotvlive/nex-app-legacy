<script setup lang="ts">
import {computed,ref,watch} from 'vue';
import {api} from '@/api';
import EnvironmentVariables from '@/components/EnvironmentVariables.vue';
import {isBusy, type InstanceDetails, type InstanceSettings, type InstanceWrapper} from '@/assets/zyneonstudios/scripts/types';

const props = defineProps<{instance:InstanceWrapper, details:InstanceDetails}>();
const emit = defineEmits<{saved:[], deleted:[]}>();
type Field = keyof InstanceSettings;
const fields: {key: Field; label:string}[] = [
  {key:'fullscreen',label:'Fullscreen'}, {key:'width',label:'Window width (px)'}, {key:'height',label:'Window height (px)'},
  {key:'memory',label:'Memory (MiB)'}, {key:'javaVersion',label:'Java runtime'},
  {key:'jvmArgs',label:'JVM arguments'}, {key:'envArgs',label:'Minecraft arguments'}, {key:'environment',label:'Environment variables'}
];
const enabled = ref(new Set<Field>());
const form = ref<InstanceSettings>({...props.details.settings});
const busy = ref(false);
const confirmDelete = ref(false);
const message = ref('');
const error = ref('');

watch(() => props.details, data => {
  form.value = {...data.settings, jvmArgs:[...data.settings.jvmArgs], envArgs:[...data.settings.envArgs], environment:{...data.settings.environment}};
  enabled.value = new Set(data.overrides);
}, {immediate:true});

function argumentsField(key:'jvmArgs'|'envArgs') {
  return computed({get:()=>form.value[key].join('\n'), set:(text:string)=>{form.value[key] = text.split(/\r?\n/);}});
}
const jvmArgs = argumentsField('jvmArgs');
const gameArgs = argumentsField('envArgs');

function toggle<K extends Field>(key:K) {
  if (enabled.value.has(key)) {
    enabled.value.delete(key);
    form.value[key] = props.details.defaults[key];
  } else enabled.value.add(key);
}

function selectedSettings() {
  const values = {...form.value, jvmArgs:form.value.jvmArgs.filter(a => a.trim()), envArgs:form.value.envArgs.filter(a => a.trim())};
  return Object.fromEntries([...enabled.value].map(key => [key, values[key]]));
}

async function change(action:'save' | 'reset' | 'delete') {
  busy.value = true; error.value = ''; message.value = '';
  try {
    const path = `/api/instances/${props.instance.key}`;
    if (action === 'delete') {
      await api(path,{method:'DELETE'});
      emit('deleted');
    } else {
      await api(path+'/settings', action === 'reset' ? {method:'DELETE'} : {method:'PUT',
        body: JSON.stringify(selectedSettings())});
      message.value = action === 'reset' ? 'Application defaults restored.' : 'Instance settings saved.';
      emit('saved');
    }
  } catch(e) { error.value = e instanceof Error ? e.message : 'Could not apply change.'; }
  finally { busy.value = false; }
}
</script>
<template>
  <div class="max-w-3xl p-5 flex flex-col gap-5">
    <form class="rounded-lg border border-zinc-700 bg-zinc-800 p-5 space-y-4" @submit.prevent="change('save')">
      <h2 class="text-lg font-semibold">Launch settings</h2>
      <div v-for="field in fields" :key="field.key" class="override-row">
        <div class="flex justify-between gap-3 items-center">
          <span v-if="field.key === 'environment'" class="font-medium text-sm">{{field.label}}</span>
          <label v-else class="font-medium" :for="'instance-'+field.key">{{field.label}}</label>
          <label class="flex gap-2 items-center text-xs text-zinc-300">
            <input type="checkbox" :checked="enabled.has(field.key)" :disabled="busy" :aria-label="'Override '+field.label" @change="toggle(field.key)"> Override
          </label>
        </div>
        <fieldset :disabled="busy || !enabled.has(field.key)" :class="{'opacity-65': !enabled.has(field.key)}">
          <label v-if="field.key === 'fullscreen'" class="flex items-center gap-2"><input id="instance-fullscreen" type="checkbox" v-model="form.fullscreen"> Start in fullscreen</label>
          <input v-else-if="field.key === 'width' || field.key === 'height'" :id="'instance-'+field.key" type="number" min="1" max="65535" required v-model.number="form[field.key]">
          <input v-else-if="field.key === 'memory'" id="instance-memory" type="number" min="256" required v-model.number="form.memory">
          <select v-else-if="field.key === 'javaVersion'" id="instance-javaVersion" v-model="form.javaVersion">
            <option value="auto">Automatic · Java {{ details.recommendedJava }}</option>
            <option v-for="major in ['25','21','17','8']" :key="major" :value="major">Java {{major}}</option>
          </select>
          <textarea v-else-if="field.key === 'jvmArgs'" id="instance-jvmArgs" rows="2" placeholder="One argument per line" spellcheck="false" v-model="jvmArgs"></textarea>
          <textarea v-else-if="field.key === 'envArgs'" id="instance-envArgs" rows="2" placeholder="One argument per line" spellcheck="false" v-model="gameArgs"></textarea>
          <EnvironmentVariables v-else hide-legend v-model="form.environment"/>
        </fieldset>
      </div>
      <div class="flex flex-wrap gap-2">
        <button :disabled="busy" class="bg-blue-600 px-4 py-2 rounded">Save settings</button>
        <button :disabled="busy" type="button" class="bg-zinc-700 px-4 py-2 rounded" @click="change('reset')">Use application defaults</button>
      </div>
    </form>
    <section class="rounded-lg border border-zinc-700 bg-zinc-800 p-5 space-y-3">
      <h2 class="font-semibold">Installation</h2>
      <p class="break-all text-sm text-zinc-300">{{details.path}}</p>
      <p v-if="confirmDelete">Permanently delete {{instance.instance.info.name}}, including its worlds and installed files?</p>
      <div class="flex flex-wrap gap-2">
        <button v-if="!confirmDelete" :disabled="busy || isBusy(instance)" class="bg-red-900 px-4 py-2 rounded" @click="confirmDelete = true">Delete instance</button>
        <template v-else><button :disabled="busy || isBusy(instance)" class="bg-red-700 px-4 py-2 rounded" @click="change('delete')">Permanently delete</button><button :disabled="busy" @click="confirmDelete = false">Cancel</button></template>
      </div>
    </section>
    <p v-if="error" role="alert" class="text-red-300">{{error}}</p>
    <p v-if="message" role="status" class="text-green-300">{{message}}</p>
  </div>
</template>
<style scoped>
label {font-size:.875rem;}
.override-row {display:grid;gap:.35rem;}
input[type=number],select,textarea {display:block; width:100%; margin-top:.3rem; padding:.45rem .65rem; border:1px solid #52525b; background:#222226; border-radius:.4rem;}
button:disabled {opacity:.55;}
</style>
