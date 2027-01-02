<template>
  <div v-if="item" class="item-page">
    <header class="item-header">
      <v-btn
        icon="mdi-arrow-left"
        variant="text"
        class="back-btn"
        title="Back to the list"
        aria-label="Back to the list"
        @click="goBack"
      />
      <div class="item-name">
        <h2 class="text-truncate">{{ item.filename }}</h2>
        <div v-if="isInList" class="text-body-small text-medium-emphasis">{{ index + 1 }} of {{ totalItems }}</div>
      </div>
      <div v-if="isInList" class="item-neighbours">
        <v-btn
          icon="mdi-chevron-left"
          variant="tonal"
          density="comfortable"
          title="Previous"
          aria-label="Previous"
          :disabled="!hasPrevious"
          @click="openPrevious"
        />
        <v-btn
          icon="mdi-chevron-right"
          variant="tonal"
          density="comfortable"
          title="Next"
          aria-label="Next"
          :disabled="!hasNext"
          @click="openNext"
        />
      </div>
    </header>

    <div class="item-actions">
      <ItemActions :item="item" @delete="deleteItemDialog = true" @toggle-favorite="onToggleFavorite" />
    </div>

    <div ref="media" class="item-media">
      <p v-if="drawing" class="text-body-medium text-center mb-3">Draw a box around the region of the tag.</p>
      <ItemMedia
        :key="item.id"
        :item="item"
        :tags="tagsWithBox"
        :box="newBox"
        :drawing="drawing"
        @draw="addTagWithBox"
      />
    </div>

    <aside class="item-panel">
      <v-card variant="flat" color="surface-light" class="mb-4">
        <v-card-title class="d-flex align-center">
          Tags
          <v-spacer />
          <v-checkbox
            v-model="showAllTags"
            density="compact"
            hide-details
            label="Show all"
            class="show-all-toggle"
          />
        </v-card-title>
        <v-card-text>
          <div v-if="shownTags.length > 0" class="tag-list">
            <v-chip
              v-for="tag in shownTags"
              :key="tag.id"
              color="primary"
              variant="tonal"
              title="Show the items with this tag"
              @click="filterByTag(tag)"
            >
              {{ getTagDisplayName(tag.name) }}: {{ parseTagValue(tag.value) }}
              <v-icon end icon="mdi-magnify" size="16" />
              <v-icon
                end
                icon="mdi-close"
                size="16"
                title="Delete the tag"
                aria-label="Delete the tag"
                @click.stop="confirmDeleteTag(tag)"
              />
            </v-chip>
          </div>
          <div v-else class="text-medium-emphasis">
            No tags for this item.
          </div>

          <div class="tag-buttons">
            <v-btn variant="tonal" color="primary" prepend-icon="mdi-plus" @click="addTagDialog = true">Add tag</v-btn>
            <v-btn
              v-if="!isVideo(item)"
              variant="text"
              :prepend-icon="drawing ? 'mdi-close' : 'mdi-selection-drag'"
              class="draw-btn"
              @click="toggleDrawing"
            >
              {{ drawing ? 'Cancel' : 'Tag a region' }}
            </v-btn>
          </div>
        </v-card-text>
      </v-card>

      <ItemInfo :item="item" />
    </aside>

    <AddTagDialog
      v-model="addTagDialog"
      v-model:box="newBox"
      :item="item"
      :tag-infos="tagInfos"
      :public-tag-infos="publicTagInfos"
      @added="fetchItem"
    />

    <ConfirmDialog
      v-model="deleteTagDialog"
      title="Delete Tag"
      :loading="deletingTag"
      @confirm="deleteTag"
    >
      Are you sure you want to delete the tag <strong>{{ getTagDisplayName(tagToDelete?.name) }}</strong>?
    </ConfirmDialog>

    <ConfirmDialog
      v-model="deleteItemDialog"
      title="Delete item"
      :loading="deletingItem"
      @confirm="deleteItem"
    >
      Are you sure you want to delete this item?
    </ConfirmDialog>
  </div>

  <div v-else class="item-waiting">
    <v-alert v-if="error" type="error" max-width="480">{{ error }}</v-alert>
    <v-progress-circular v-else indeterminate color="primary" size="48" />
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { buildTagSearch, getDatasetPath, isVideo, parseTagValue } from '~/utils/itemUtils'

// The same page goes from one item to another
definePageMeta({ key: 'item' })

const route = useRoute()
const router = useRouter()
const { $carabassa, $notification } = useNuxtApp()
const datasetStore = useDatasetStore()
const { isFavorite } = useItemActions()
const {
  index, totalItems, isInList, hasPrevious, hasNext, openPrevious, openNext, markFavorite
} = useListNeighbours()

const item = ref(null)
const error = ref(null)

useHead({ title: () => item.value?.filename })

const tagInfos = ref([])
const publicTagInfos = ref([])
const showAllTags = ref(false)

const addTagDialog = ref(false)
const newBox = ref(null) // The region of the photo for the tag that is being added
const media = ref(null)
const drawing = ref(false)

const tagToDelete = ref(null)
const deleteTagDialog = ref(false)
const deletingTag = ref(false)

const deleteItemDialog = ref(false)
const deletingItem = ref(false)

const shownTags = computed(() =>
  (item.value.tags ?? []).filter(tag => showAllTags.value || !tag.name.startsWith('meta.')))

const tagsWithBox = computed(() => shownTags.value
  .filter(tag => tag.boundingBox)
  .map(({ id, name, value, boundingBox }) =>
    ({ id, boundingBox, label: value ? parseTagValue(value) : getTagDisplayName(name) })))

const getTagDisplayName = (tagName) =>
  tagInfos.value.find(tagInfo => tagInfo.tagName === tagName)?.alias || tagName

let lastFetch = 0

// Its tags can change while it is being read: only the last answer counts
const fetchItem = async () => {
  const fetchNumber = ++lastFetch
  error.value = null
  try {
    datasetStore.dataset = await $carabassa.getDatasetByName(route.params.name)
    const fetchedItem = await $carabassa.getItem({ id: route.params.id, datasetId: datasetStore.dataset.id })
    if (fetchNumber === lastFetch) item.value = fetchedItem
  } catch (err) {
    if (fetchNumber !== lastFetch) return
    console.error('Error fetching item details:', err)
    if (String(item.value?.id) !== String(route.params.id)) item.value = null
    error.value = 'Failed to load item details.'
    $notification.alert('Failed to load item details: ' + (err.message || 'Unknown error'))
  }
}

const loadTagInfos = async () => {
  try {
    tagInfos.value = await $carabassa.getTagInfos()
    publicTagInfos.value = await $carabassa.getPublicTagInfos()
  } catch (err) {
    console.warn('Failed to load tag info:', err)
  }
}

onMounted(() => {
  fetchItem()
  loadTagInfos()
})

watch(() => [route.params.name, route.params.id], () => {
  drawing.value = false
  newBox.value = null
  fetchItem()
})

const toggleDrawing = () => {
  drawing.value = !drawing.value
  // in a phone the photo may be out of sight
  if (drawing.value) media.value.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
}

const addTagWithBox = (box) => {
  drawing.value = false
  newBox.value = box
  addTagDialog.value = true
}

const confirmDeleteTag = (tag) => {
  tagToDelete.value = tag
  deleteTagDialog.value = true
}

const deleteTag = async () => {
  deletingTag.value = true
  try {
    await $carabassa.deleteItemTag(item.value, tagToDelete.value.id)
    await fetchItem()
    deleteTagDialog.value = false
  } catch (err) {
    console.error('Error deleting tag:', err)
    $notification.alert('Failed to delete tag: ' + (err.message || 'Unknown error'))
  } finally {
    deletingTag.value = false
  }
}

const filterByTag = (tag) => {
  router.push({
    path: getDatasetPath(route.params.name),
    query: { search: buildTagSearch(getTagDisplayName(tag.name), tag.value) }
  })
}

const onToggleFavorite = (changedItem) => markFavorite(changedItem.id, isFavorite(changedItem))

// An item that was opened with a link comes from nowhere: then, to the list of its dataset
const goBack = () => {
  if (router.options.history.state.back) router.back()
  else router.push(getDatasetPath(route.params.name))
}

const deleteItem = async () => {
  deletingItem.value = true
  try {
    await $carabassa.deleteItem(item.value)
    datasetStore.removeListItem(item.value.id)
    deleteItemDialog.value = false
    goBack()
  } catch (err) {
    console.error('Error deleting item:', err)
    $notification.alert('Failed to delete item: ' + (err.message || 'Unknown error'))
  } finally {
    deletingItem.value = false
  }
}
</script>

<style scoped>
.item-page {
  --media-height: calc(100dvh - var(--v-layout-top) - 112px);
  display: grid;
  grid-template:
    "header actions" auto
    "media  panel" 1fr
    / minmax(0, 1fr) 360px;
  gap: 16px 24px;
  padding: 16px 24px 24px;
}
.item-header {
  grid-area: header;
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
/* It takes the space that is left, so that the buttons are always in the same place */
.item-name {
  flex: 1;
  min-width: 0;
}
.item-name h2 {
  margin: 0;
  font-size: 1.25rem;
  line-height: 1.3;
}
.item-neighbours {
  display: flex;
  flex: none;
  gap: 8px;
}
.item-actions {
  grid-area: actions;
  display: flex;
  justify-content: end;
}
.item-media {
  position: sticky;
  top: calc(var(--v-layout-top) + 16px);
  grid-area: media;
  align-self: start;
  min-width: 0;
}
.item-panel {
  grid-area: panel;
  min-width: 0;
}
.show-all-toggle {
  flex: none;
}
.show-all-toggle :deep(.v-label) {
  font-size: 0.875rem;
}
.tag-list,
.tag-buttons {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.tag-buttons {
  margin-top: 16px;
}
.item-waiting {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 60vh;
  padding: 24px;
}

/* One thing below the other. The actions are after the photo, near the thumb. */
@media (max-width: 959px) {
  .item-page {
    --media-height: 65vh;
    grid-template:
      "header" auto
      "media" auto
      "actions" auto
      "panel" auto
      / minmax(0, 1fr);
    padding: 8px 12px 24px;
  }
  .item-header {
    gap: 4px;
  }
  .item-name h2 {
    font-size: 1.0625rem;
  }
  .item-media {
    position: static;
  }
  .item-actions {
    justify-content: space-around;
  }
}
</style>
