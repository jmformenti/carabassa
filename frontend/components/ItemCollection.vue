<template>
  <div>
    <v-container>
      <v-row v-if="showNoDatasetMessage">
        <v-col>
          <v-alert
            type="info"
            variant="tonal"
          >
            Dataset not found.
          </v-alert>
        </v-col>
      </v-row>
      
      <div v-if="hasDataset">
        <h2
          v-if="title"
          class="text-headline-small text-orange-darken-4 mt-0 mb-4"
        >
          {{ title }}
        </h2>

        <ItemSearch
          v-if="allowSearch"
          v-model="searchString"
          v-model:sort-field="selectedSortField"
          v-model:sort-direction="selectedSortDirection"
          @search="search"
        />

        <v-row v-if="searchError">
          <v-col>
            <v-alert
              type="error"
              variant="tonal"
              closable
              @click:close="searchError = null"
            >
              {{ searchError }}
            </v-alert>
          </v-col>
        </v-row>

        <v-row v-if="searched" class="mb-3">
          <v-col class="d-flex align-center">
            <div class="text-body-medium">
              {{ totalItems }} found
            </div>
            <v-spacer />
            <v-btn
              v-if="selectedItems.length > 0"
              color="orange-darken-2"
              variant="tonal"
              prepend-icon="mdi-trash-can-outline"
              class="ml-2"
              @click="confirmBulkDelete"
            >
              Delete ({{ selectedItems.length }})
            </v-btn>
            <v-btn
              v-if="allowUpload"
              color="orange-darken-2"
              variant="tonal"
              prepend-icon="mdi-upload"
              class="ml-2"
              @click="importDialog = true"
            >
              Upload
            </v-btn>
          </v-col>
        </v-row>

        <ItemList
          :items="items"
          :searched="searched"
          :loading="loading"
          :selectable="true"
          :selected-items="selectedIds"
          @select="expandItem"
          @toggle-select="toggleSelect"
          @delete="confirmDelete"
          @toggle-favorite="onToggleFavorite"
        />

        <v-row>
          <v-col>
            <div
              v-if="moreFailed"
              class="text-body-medium text-center mt-4"
            >
              Could not load more items.
              <v-btn
                variant="text"
                color="orange-darken-2"
                @click="loadMore"
              >
                Retry
              </v-btn>
            </div>
            <div
              v-else-if="leftItems > 0"
              class="text-body-medium text-center mt-4"
            >
              {{ leftItems }} items left
            </div>
          </v-col>
        </v-row>
      </div>

      <div
        v-if="!datasetsLoaded"
        class="text-center mt-12"
      >
        <v-progress-circular
          size="50"
          width="5"
          indeterminate
          color="primary"
        />
      </div>
    </v-container>

    <ItemDetailOverlay
      v-model="overlay"
      :item="selectedItem"
      :has-previous="hasPrevious"
      :has-next="hasNext"
      @previous="previousImage"
      @next="nextImage"
      @delete="confirmDelete"
    />

    <ImportDialog
      v-if="allowUpload"
      v-model="importDialog"
      @imported="getItems"
    />

    <v-dialog
      v-model="deleteDialog"
      max-width="400"
    >
      <v-card>
        <v-card-title>Delete item</v-card-title>
        <v-card-text>Are you sure you want to delete this item?</v-card-text>
        <v-card-actions>
          <v-spacer />
          <v-btn
            color="orange-darken-2"
            @click="deleteDialog = false"
          >
            Cancel
          </v-btn>
          <v-btn
            color="orange-darken-2"
            @click="deleteItem"
          >
            Delete
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <v-dialog
      v-model="bulkDeleteDialog"
      max-width="400"
    >
      <v-card>
        <v-card-title>Delete items</v-card-title>
        <v-card-text>Are you sure you want to delete {{ selectedItems.length }} selected items?</v-card-text>
        <v-card-actions>
          <v-spacer />
          <v-btn
            color="orange-darken-2"
            @click="bulkDeleteDialog = false"
          >
            Cancel
          </v-btn>
          <v-btn
            color="orange-darken-2"
            :loading="deletingBulk"
            @click="deleteSelectedItems"
          >
            Delete
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDatasetStore } from '../stores/dataset'

const DEFAULT_SORT = 'archiveTime,desc'

const props = defineProps({
  title: {
    type: String,
    default: ''
  },
  fixedSearch: {
    type: String,
    default: ''
  },
  allowSearch: {
    type: Boolean,
    default: true
  },
  allowUpload: {
    type: Boolean,
    default: true
  },
  favorites: {
    type: Boolean,
    default: false
  }
})

const route = useRoute()
const router = useRouter()
const datasetStore = useDatasetStore()
const { $carabassa, $notification } = useNuxtApp()
const { isFavorite } = useItemActions()

// Use fixedSearch if provided, otherwise route search
const effectiveSearch = computed(() => {
  if (props.favorites) return ''
  if (props.fixedSearch) return props.fixedSearch
  return route.query.search || ''
})
const effectiveSort = computed(() => route.query.sort || DEFAULT_SORT)

const storedState = datasetStore.listState
const isSameList = String(storedState.datasetName ?? '') === String(route.params.name ?? '') &&
  !!storedState.isFavorites === !!props.favorites &&
  storedState.sort === effectiveSort.value &&
  (props.favorites || String(storedState.searchString ?? '') === String(effectiveSearch.value ?? ''))

const initialState = isSameList
  ? storedState
  : {
    datasetName: route.params.name,
    isFavorites: !!props.favorites,
    items: [],
    totalItems: 0,
    searchString: effectiveSearch.value,
    scrollPosition: 0,
    searched: false
  }

const searchString = ref(initialState.searchString)
const searched = ref(initialState.searched)
const overlay = ref(false)
const selectedItem = ref(null)
const deleteDialog = ref(false)
const selectedSortField = ref('')
const selectedSortDirection = ref('')
const searchError = ref(null)

const selectedIds = ref([])
const bulkDeleteDialog = ref(false)
const deletingBulk = ref(false)
const importDialog = ref(false)

const hasDataset = computed(() => props.favorites || !!datasetStore.dataset)
const datasetsLoaded = computed(() => datasetStore.datasetsLoaded)
const showNoDatasetMessage = computed(() => datasetStore.datasetsLoaded && !hasDataset.value)

const combinedSort = computed(() => `${selectedSortField.value},${selectedSortDirection.value}`)

const { items, totalItems, loading, moreFailed, leftItems, hasMore, clear, reload, loadMore, remove } = useItemPages(
  (page, size) => props.favorites
    ? $carabassa.getFavorites(page, size, combinedSort.value)
    : $carabassa.getItems(page, size, effectiveSearch.value, combinedSort.value),
  initialState
)

// Only the items of the list, although others were selected in a previous search
const selectedItems = computed(() => items.value.filter(item => selectedIds.value.includes(item.id)))

const selectedIndex = computed(() => items.value.indexOf(selectedItem.value))
const hasPrevious = computed(() => selectedIndex.value > 0)
const hasNext = computed(() => selectedIndex.value < items.value.length - 1 || hasMore.value)

const getItems = async () => {
  searchError.value = null
  searched.value = false
  if (!hasDataset.value) {
    clear()
    return
  }
  try {
    if (await reload()) searched.value = true
  } catch (err) {
    searchError.value = err.data?.message || 'An error occurred while searching.'
    console.error(err)
  }
}

// The list is shown again as it is now when the user comes back to it
watch([items, totalItems, searched], () => {
  datasetStore.setListState({
    datasetName: route.params.name || null,
    isFavorites: props.favorites,
    searchString: effectiveSearch.value,
    sort: combinedSort.value,
    items: [...items.value],
    totalItems: totalItems.value,
    searched: searched.value
  })
}, { deep: 1 })

const search = async () => {
  if (!hasDataset.value) return
  if (props.fixedSearch) return

  const query = { ...route.query }
  if (searchString.value) query.search = searchString.value
  else delete query.search
  
  query.sort = combinedSort.value
  
  // A different search or order is loaded when the URL changes: here, only the same one again
  const isSameSearch = (query.search ?? '') === effectiveSearch.value && query.sort === effectiveSort.value
  await router.push({ query })
  if (isSameSearch) getItems()
}

const expandItem = (item) => {
  selectedItem.value = item
  overlay.value = true
  window.addEventListener('keydown', handleKeyDown)
}

const previousImage = () => {
  if (selectedIndex.value > 0) {
    selectedItem.value = items.value[selectedIndex.value - 1]
  }
}

const nextImage = async () => {
  if (selectedIndex.value < items.value.length - 1) {
    selectedItem.value = items.value[selectedIndex.value + 1]
  } else if (hasMore.value) {
    await loadMore()
    if (items.value.length > selectedIndex.value + 1) {
      selectedItem.value = items.value[selectedIndex.value + 1]
    }
  }
}

const handleKeyDown = (e) => {
  if (!overlay.value) return
  if (e.key === 'ArrowLeft') previousImage()
  if (e.key === 'ArrowRight') nextImage()
  if (e.key === 'Escape') overlay.value = false
}

const confirmDelete = (item) => {
  selectedItem.value = item
  deleteDialog.value = true
}

const deleteItem = async () => {
  try {
    const itemId = selectedItem.value.id
    await $carabassa.deleteItem(selectedItem.value)
    deleteDialog.value = false
    overlay.value = false
    remove([itemId])
    selectedItem.value = null
  } catch (err) {
    console.error('Error deleting item:', err)
    $notification.alert('Failed to delete item: ' + (err.message || 'Unknown error'))
  }
}

const toggleSelect = (item) => {
  const index = selectedIds.value.indexOf(item.id)
  if (index === -1) {
    selectedIds.value.push(item.id)
  } else {
    selectedIds.value.splice(index, 1)
  }
}

const onToggleFavorite = (item) => {
  if (props.favorites && !isFavorite(item)) {
    remove([item.id])
  }
}

const confirmBulkDelete = () => {
  bulkDeleteDialog.value = true
}

const deleteSelectedItems = async () => {
  deletingBulk.value = true
  const selected = selectedItems.value
  const failures = []
  for (const item of selected) {
    try {
      await $carabassa.deleteItem(item)
    } catch (err) {
      console.error('Error deleting item:', err)
      failures.push({ id: item.id, reason: err.message || 'Unknown error' })
    }
  }
  selectedIds.value = failures.map(failure => failure.id)
  remove(selected.map(item => item.id).filter(id => !selectedIds.value.includes(id)))
  bulkDeleteDialog.value = false
  deletingBulk.value = false
  if (failures.length > 0) {
    $notification.alert(`Failed to delete ${failures.length} of ${selected.length} items: ${failures[0].reason}`)
  }
}

const loadMoreAtTheEnd = () => {
  const bottomOfWindow = Math.ceil(document.documentElement.scrollTop + window.innerHeight) >= document.documentElement.offsetHeight
  if (bottomOfWindow && !moreFailed.value) loadMore()
}

// The end can still be in sight with the new items, and then there is nothing to scroll:
// in a tall window, or when a page brings only a few
watch([items, searched], () => {
  if (searched.value) loadMoreAtTheEnd()
}, { deep: 1, flush: 'post' })

const applySortFromRoute = () => {
  const [field, direction] = effectiveSort.value.split(',')
  selectedSortField.value = field
  selectedSortDirection.value = direction || 'desc'
}
applySortFromRoute()

onMounted(async () => {
  window.onscroll = loadMoreAtTheEnd

  watch(() => datasetStore.datasetsLoaded, (loaded) => {
    if (loaded && !props.favorites) {
      selectDatasetFromRoute()
    }
  }, { immediate: true })

  if (props.favorites) {
    if (items.value.length === 0) {
      getItems()
    }
  } else if (datasetStore.datasetsLoaded && datasetStore.dataset && datasetStore.dataset.name === route.params.name) {
    if (items.value.length === 0) {
      getItems()
    } else if (datasetStore.listState.scrollPosition > 0) {
      setTimeout(() => {
        window.scrollTo(0, datasetStore.listState.scrollPosition)
      }, 100)
    }
  }
})

onUnmounted(() => {
  datasetStore.setListState({
    scrollPosition: window.pageYOffset || document.documentElement.scrollTop
  })
  window.onscroll = null
  window.removeEventListener('keydown', handleKeyDown)
})

const selectDatasetFromRoute = async () => {
  const datasetName = route.params.name
  if (datasetName && (!datasetStore.dataset || datasetStore.dataset.name !== datasetName)) {
    try {
      const data = await $carabassa.getDatasetByName(datasetName)
      datasetStore.dataset = data
    } catch (err) {
      console.error('Error loading dataset from route:', err)
    }
  }
}

watch(() => route.params.name, (newName) => {
  if (newName && !props.favorites) selectDatasetFromRoute()
})

watch([effectiveSearch, effectiveSort], ([newSearch]) => {
  if (!props.fixedSearch) {
    searchString.value = newSearch
  }
  applySortFromRoute()
  getItems()
})

watch(overlay, (val) => {
  if (!val) window.removeEventListener('keydown', handleKeyDown)
})

watch(() => datasetStore.dataset, (newVal) => {
  if (newVal && !props.favorites) {
    getItems()
  }
})

watch(() => props.favorites, getItems)
</script>