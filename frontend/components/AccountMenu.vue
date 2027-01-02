<template>
  <v-menu v-model="isOpen" :close-on-content-click="false" width="256" offset="8">
    <template #activator="{ props: menuProps }">
      <v-btn v-if="compact" v-bind="menuProps" icon variant="text" :aria-label="`Account of ${username}`">
        <v-avatar color="secondary" size="32">{{ initial }}</v-avatar>
      </v-btn>
      <v-list v-else nav class="pa-3">
        <v-list-item v-bind="menuProps" :title="username" :subtitle="role" append-icon="mdi-unfold-more-horizontal">
          <template #prepend>
            <v-avatar color="secondary" size="32" class="mr-3">{{ initial }}</v-avatar>
          </template>
        </v-list-item>
      </v-list>
    </template>

    <v-card>
      <v-list nav density="comfortable" @click="isOpen = false">
        <v-list-item v-if="compact" :title="username" :subtitle="role" />
        <v-list-item to="/user" prepend-icon="mdi-account-outline" title="Profile" />
        <v-list-item
          v-if="authStore.isAdmin"
          to="/admin/users"
          prepend-icon="mdi-account-group-outline"
          title="Users"
        />
        <v-list-item v-if="showPwaDebug" to="/pwa-debug" prepend-icon="mdi-bug-outline" title="PWA Debug" />
        <v-list-item prepend-icon="mdi-logout" title="Logout" @click="$emit('logout')" />
      </v-list>

      <v-divider />

      <div class="d-flex align-center justify-space-between pa-3 pl-4">
        <div>
          <div class="text-body-medium">Theme</div>
          <div class="text-body-small text-medium-emphasis">{{ themeTitle }}</div>
        </div>
        <v-btn-toggle v-model="themeChoice" mandatory density="comfortable" variant="text" color="primary" rounded="lg">
          <v-btn
            v-for="{ name, icon, title } in THEMES"
            :key="name"
            :value="name"
            :icon="icon"
            :title="title"
            :aria-label="title"
            min-width="40"
          />
        </v-btn-toggle>
      </div>

      <div v-if="appVersion" class="text-body-small text-medium-emphasis px-4 pb-3">
        Carabassa {{ appVersion }}
      </div>
    </v-card>
  </v-menu>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'

// What the user can do with the account and with the look of the app
defineProps({
  // Only the initial of the user, where there is little space
  compact: {
    type: Boolean,
    default: false
  }
})

defineEmits(['logout'])

const THEMES = [
  { name: 'system', icon: 'mdi-monitor-cellphone', title: 'Same as device' },
  { name: 'light', icon: 'mdi-weather-sunny', title: 'Always light' },
  { name: 'dark', icon: 'mdi-weather-night', title: 'Always dark' }
]

const authStore = useAuthStore()
const { themeChoice } = useThemeChoice()
const { appVersion } = useRuntimeConfig().public

const isOpen = ref(false)
const showPwaDebug = ref(false)

const username = computed(() => authStore.username ?? '')
const role = computed(() => authStore.role ?? '')
const initial = computed(() => username.value.charAt(0).toUpperCase())
const themeTitle = computed(() => THEMES.find(({ name }) => name === themeChoice.value).title)

onMounted(() => {
  const isAndroid = /Android/i.test(navigator.userAgent)
  showPwaDebug.value = isAndroid && window.matchMedia('(display-mode: browser)').matches
})
</script>
