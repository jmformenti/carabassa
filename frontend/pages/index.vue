<template>
  <v-empty-state
    v-if="datasetsLoaded && !hasDataset"
    icon="mdi-image-off-outline"
    title="No dataset found."
    text="The photos are kept in datasets, and there is none yet."
  />
</template>

<script setup>
import { computed, watch, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useDatasetStore } from '../stores/dataset'
import { getDatasetPath } from '~/utils/itemUtils'

const datasetStore = useDatasetStore()
const router = useRouter()
const { $carabassa } = useNuxtApp()

const hasDataset = computed(() => !!datasetStore.dataset)
const datasetsLoaded = computed(() => datasetStore.datasetsLoaded)

// Redirect to the dataset page as soon as one is selected/available
watch(() => datasetStore.dataset, (newDataset) => {
  if (newDataset) {
    router.replace(getDatasetPath(newDataset.name))
  }
}, { immediate: true })

onMounted(async () => {
  if (datasetsLoaded.value && !hasDataset.value) {
    try {
      const datasets = await $carabassa.getDatasets()
      if (datasets && datasets.length > 0) {
        datasetStore.dataset = datasets[0]
      }
    } catch (e) {
      console.error('Error fetching datasets on index page:', e)
    }
  }
})
</script>
