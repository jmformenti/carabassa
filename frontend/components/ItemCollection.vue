<template>
  <div class="item-collection">
    <v-empty-state
      v-if="showNoDatasetMessage"
      icon="mdi-image-off-outline"
      title="Dataset not found."
      text="Choose another one in the menu."
    />

    <template v-else>
      <div v-show="!isSelecting" class="list-bar">
        <h2 v-if="title" class="text-headline-small">{{ title }}</h2>
        <ItemSearch
          v-if="allowSearch && hasDataset"
          v-model="searchString"
          v-model:sort-field="selectedSortField"
          v-model:sort-direction="selectedSortDirection"
          @search="search"
        />
        <div v-if="searched" class="list-count text-body-medium text-medium-emphasis">
          {{ totalItems }} found
        </div>
        <div v-if="searched" class="list-buttons">
          <v-btn
            v-if="items.length > 0"
            variant="text"
            prepend-icon="mdi-checkbox-multiple-marked-circle-outline"
            aria-label="Select"
            @click="selectMode = true"
          >
            Select
          </v-btn>
          <v-btn
            v-if="allowUpload"
            color="primary"
            variant="flat"
            prepend-icon="mdi-upload"
            aria-label="Upload"
            @click="importDialog = true"
          >
            Upload
          </v-btn>
        </div>
      </div>

      <div v-if="isSelecting" class="list-bar list-bar--selecting">
        <v-btn icon="mdi-close" variant="text" title="Stop selecting" aria-label="Stop selecting" @click="stopSelecting" />
        <div class="text-body-large">
          {{ selectedItems.length > 0 ? `${selectedItems.length} selected` : 'Choose the ones you want' }}
        </div>
        <v-spacer />
        <v-btn
          v-if="selectedItems.length > 0"
          color="error"
          variant="flat"
          prepend-icon="mdi-delete"
          @click="confirmBulkDelete"
        >
          Delete ({{ selectedItems.length }})
        </v-btn>
      </div>

      <v-alert
        v-if="searchError"
        type="error"
        closable
        class="mb-4"
        @click:close="searchError = null"
      >
        {{ searchError }}
      </v-alert>

      <v-empty-state v-if="searched && !loading && items.length === 0" v-bind="emptyMessage">
        <template v-if="emptyMessage.action" #actions>
          <v-btn color="primary" variant="tonal" @click="emptyMessage.action">{{ emptyMessage.actionText }}</v-btn>
        </template>
      </v-empty-state>

      <ItemList
        :items="items"
        :date-field="dateField"
        :loading="loading || !hasDataset"
        :left-items="leftItems"
        :more-failed="moreFailed"
        selectable
        :selecting="isSelecting"
        :selected-items="selectedIds"
        @select="viewItem"
        @toggle-select="toggleSelect"
        @delete="confirmDelete"
        @toggle-favorite="onToggleFavorite"
        @retry="loadMore"
      />
    </template>

    <ItemDetailOverlay
      v-model="isViewerOpen"
      :item="viewedItem"
      :has-previous="hasPrevious"
      :has-next="hasNext"
      deletable
      @previous="viewPrevious"
      @next="viewNext"
      @delete="confirmDelete"
      @toggle-favorite="onToggleFavorite"
    />

    <ImportDialog
      v-if="allowUpload"
      v-model="importDialog"
      @imported="getItems"
    />

    <ConfirmDialog
      v-model="deleteDialog"
      title="Delete item"
      @confirm="deleteItem"
    >
      Are you sure you want to delete this item?
    </ConfirmDialog>

    <ConfirmDialog
      v-model="bulkDeleteDialog"
      title="Delete items"
      :loading="deletingBulk"
      @confirm="deleteSelectedItems"
    >
      Are you sure you want to delete {{ selectedItems.length }} selected items?
    </ConfirmDialog>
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
    searched: false,
    searchString: effectiveSearch.value,
    scrollPosition: 0
  }

const searchString = ref(initialState.searchString)
const itemToDelete = ref(null)
const deleteDialog = ref(false)
const selectedSortField = ref('')
const selectedSortDirection = ref('')
const searchError = ref(null)

const selectMode = ref(false)
const selectedIds = ref([])
const bulkDeleteDialog = ref(false)
const deletingBulk = ref(false)
const importDialog = ref(false)

const hasDataset = computed(() => props.favorites || !!datasetStore.dataset)
const showNoDatasetMessage = computed(() => datasetStore.datasetsLoaded && !hasDataset.value)

const combinedSort = computed(() => `${selectedSortField.value},${selectedSortDirection.value}`)

const {
  items, totalItems, searched, loading, moreFailed, leftItems, hasMore, clear, reload, loadMore, remove
} = useItemPages(
  (page, size) => props.favorites
    ? $carabassa.getFavorites(page, size, combinedSort.value)
    : $carabassa.getItems(page, size, effectiveSearch.value, combinedSort.value),
  initialState
)

const {
  isViewerOpen, viewedItem, hasPrevious, hasNext, viewItem, viewPrevious, viewNext, leaveItem
} = useItemViewer({ items, hasMore, loadMore })

// Only the items of the list, although others were selected in a previous search
const selectedItems = computed(() => items.value.filter(item => selectedIds.value.includes(item.id)))
const isSelecting = computed(() => selectMode.value || selectedItems.value.length > 0)

// The list puts together the items of each day when it is ordered by one of these
const dateField = computed(() =>
  ['archiveTime', 'creation'].find(field => effectiveSort.value.startsWith(`${field},`)) ?? '')

const emptyMessage = computed(() => {
  if (props.favorites) {
    return {
      icon: 'mdi-star-outline',
      title: 'No favorites yet',
      text: 'Mark a photo with the star and you will find it here.'
    }
  }
  if (effectiveSearch.value) {
    return {
      icon: 'mdi-image-search-outline',
      title: 'Nothing found',
      text: `There are no photos or videos for ${effectiveSearch.value}`,
      actionText: 'See all of them',
      action: () => {
        searchString.value = ''
        search()
      }
    }
  }
  return {
    icon: 'mdi-image-plus-outline',
    title: 'No photos yet',
    text: 'The photos and videos that you upload will be here.',
    actionText: 'Upload',
    action: () => { importDialog.value = true }
  }
})

const getItems = async () => {
  searchError.value = null
  if (!hasDataset.value) {
    clear()
    return
  }
  try {
    await reload()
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

const confirmDelete = (item) => {
  itemToDelete.value = item
  deleteDialog.value = true
}

const deleteItem = async () => {
  const item = itemToDelete.value
  try {
    await $carabassa.deleteItem(item)
    deleteDialog.value = false
    leaveItem(item)
    remove([item.id])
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

const stopSelecting = () => {
  selectMode.value = false
  selectedIds.value = []
}

const onToggleFavorite = (item) => {
  if (props.favorites && !isFavorite(item)) {
    leaveItem(item)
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
  selectMode.value = false
  bulkDeleteDialog.value = false
  deletingBulk.value = false
  if (failures.length > 0) {
    $notification.alert(`Failed to delete ${failures.length} of ${selected.length} items: ${failures[0].reason}`)
  }
}

const applySortFromRoute = () => {
  const [field, direction] = effectiveSort.value.split(',')
  selectedSortField.value = field
  selectedSortDirection.value = direction || 'desc'
}
applySortFromRoute()

onMounted(async () => {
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

watch(() => datasetStore.dataset, (newVal) => {
  if (newVal && !props.favorites) {
    getItems()
  }
})

watch(() => props.favorites, getItems)
</script>

<style scoped>
.item-collection {
  --page-padding: 24px;
  padding: 0 var(--page-padding) 24px;
}
/* Always at hand, although the list is very long */
.list-bar {
  position: sticky;
  top: var(--v-layout-top);
  z-index: 5;
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 80px;
  padding-block: 12px;
  background: rgb(var(--v-theme-background));
}
.list-bar h2 {
  margin-bottom: 0;
}
.list-bar :deep(.search-field) {
  max-width: 640px;
}
.list-bar :deep(.search-order) {
  order: 1;
  margin-left: auto;
}
.list-count {
  padding-inline: 8px;
  white-space: nowrap;
}
.v-empty-state {
  min-height: 50vh;
}
.list-buttons {
  display: flex;
  order: 2;
  gap: 8px;
  margin-left: auto;
}
.item-search ~ .list-buttons {
  margin-left: 0;
}

/* In a phone the search goes above the rest, and only the selection stays at the top */
@media (max-width: 599px) {
  .item-collection {
    --page-padding: 12px;
  }
  .list-bar {
    flex-wrap: wrap;
    min-height: 64px;
  }
  .list-bar:not(.list-bar--selecting) {
    position: static;
  }
  .list-bar :deep(.search-field) {
    flex: 1 0 100%;
    max-width: none;
  }
  /* Only the icon, so that everything is in one line */
  .list-buttons .v-btn {
    min-width: 40px;
    padding-inline: 10px;
  }
  .list-buttons :deep(.v-btn__prepend) {
    margin: 0;
  }
  .list-buttons :deep(.v-btn__content) {
    display: none;
  }
}
</style>
