<template>
  <v-navigation-drawer v-if="!mobile" permanent floating color="sidebar" width="248">
    <NuxtLink to="/" class="brand pa-4 pb-2">
      <img src="/favicon.svg" alt="" width="32" height="32">
      Carabassa
    </NuxtLink>

    <v-list nav density="compact" class="pa-3">
      <v-list-item
        v-for="{ title, to, icon, activeIcon } in PAGES"
        :key="to"
        :to="to"
        :prepend-icon="route.path === to ? activeIcon : icon"
        :title="title"
      />
      <!-- The last ones, as there can be many -->
      <template v-if="datasets.length > 0">
        <v-divider class="my-3" />
        <v-list-subheader>Datasets</v-list-subheader>
        <v-list-item
          v-for="dataset in datasets"
          :key="dataset.id"
          :to="getDatasetPath(dataset.name)"
          :active="isOpen(dataset)"
          :prepend-icon="isOpen(dataset) ? 'mdi-image-multiple' : 'mdi-image-multiple-outline'"
          :title="dataset.name"
        />
      </template>
    </v-list>

    <template #append>
      <AccountMenu v-if="authStore.isAuthenticated" @logout="$emit('logout')" />
    </template>
  </v-navigation-drawer>

  <template v-else>
    <v-app-bar flat height="56" color="background" class="border-b px-2">
      <NuxtLink to="/" class="brand mr-2" aria-label="Carabassa">
        <img src="/favicon.svg" alt="" width="32" height="32">
        <template v-if="!showDatasets">Carabassa</template>
      </NuxtLink>
      <v-menu v-if="showDatasets" max-height="70vh">
        <template #activator="{ props: menuProps }">
          <v-btn v-bind="menuProps" append-icon="mdi-chevron-down" class="dataset-button">
            {{ datasetStore.dataset?.name ?? 'Choose a dataset' }}
          </v-btn>
        </template>
        <v-list nav>
          <v-list-item
            v-for="dataset in datasets"
            :key="dataset.id"
            :to="getDatasetPath(dataset.name)"
            :active="isOpen(dataset)"
            :title="dataset.name"
          />
        </v-list>
      </v-menu>
      <v-spacer />
      <AccountMenu v-if="authStore.isAuthenticated" compact @logout="$emit('logout')" />
    </v-app-bar>

    <v-bottom-navigation grow height="64" color="primary" bg-color="background" elevation="0" class="border-t">
      <v-btn :to="photosPath" :active="isPhotos" @click="goToTheTop">
        <v-icon :icon="isPhotos ? 'mdi-image-multiple' : 'mdi-image-multiple-outline'" />
        Photos
      </v-btn>
      <v-btn v-for="{ title, to, icon, activeIcon } in PAGES" :key="to" :to="to">
        <v-icon :icon="route.path === to ? activeIcon : icon" />
        {{ title }}
      </v-btn>
    </v-bottom-navigation>
  </template>
</template>

<script setup>
import { computed } from 'vue'
import { useDisplay } from 'vuetify'
import { getDatasetPath } from '~/utils/itemUtils'

// How to go from one place to another: at the side on a computer, and at the top and the bottom
// where there is no space for it
const props = defineProps({
  datasets: {
    type: Array,
    default: () => []
  }
})

defineEmits(['logout'])

const PAGES = [
  { title: 'Favorites', to: '/favorites', icon: 'mdi-star-outline', activeIcon: 'mdi-star' },
  { title: 'Ask', to: '/ask', icon: 'mdi-comment-question-outline', activeIcon: 'mdi-comment-question' }
]

const route = useRoute()
const { mobile } = useDisplay()
const authStore = useAuthStore()
const datasetStore = useDatasetStore()

const isOpen = (dataset) => dataset.name === route.params.name

const isPhotos = computed(() => route.path === '/' || route.path.startsWith('/dataset/'))
const photosPath = computed(() => datasetStore.dataset ? getDatasetPath(datasetStore.dataset.name) : '/')

// The other pages do not depend on the dataset
const showDatasets = computed(() => props.datasets.length > 0 && (isPhotos.value || route.path === '/ask'))

const goToTheTop = () => {
  if (route.path === photosPath.value) window.scrollTo({ top: 0, behavior: 'smooth' })
}
</script>

<style scoped>
.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  color: inherit;
  font-size: 1.25rem;
  font-weight: 700;
  letter-spacing: -0.02em;
  text-decoration: none;
}
/* In the side menu the icon already says which one is open: the text stays easy to read */
.v-navigation-drawer :deep(.v-list-item--active) {
  color: inherit;
  font-weight: 600;
}
.v-navigation-drawer :deep(.v-list-item--active .v-list-item__prepend .v-icon) {
  color: rgb(var(--v-theme-primary));
  opacity: 1;
}
/* The open page has its icon in a pill, and not the whole button painted */
.v-bottom-navigation :deep(.v-btn__overlay) {
  display: none;
}
.v-bottom-navigation :deep(.v-btn .v-icon) {
  width: 56px;
  height: 28px;
  border-radius: 14px;
}
.v-bottom-navigation :deep(.v-btn--active) {
  color: rgb(var(--v-theme-primary));
}
.v-bottom-navigation :deep(.v-btn--active .v-icon) {
  background: rgba(var(--v-theme-primary), 0.16);
}
/* A long name is cut, and leaves its place to the account */
.dataset-button {
  flex: 0 1 auto;
  min-width: 0;
  font-size: 1rem;
  font-weight: 650;
}
.dataset-button :deep(.v-btn__content) {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>
