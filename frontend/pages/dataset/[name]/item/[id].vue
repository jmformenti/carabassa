<template>
  <div>
    <v-container v-if="item">
      <v-row>
        <v-col>
          <div class="d-flex align-center mb-4">
            <v-btn icon="mdi-arrow-left" variant="text" class="mr-4 back-btn" @click="router.back()" />
            <h2 class="text-headline-large my-0 mr-2">{{ item.filename }}</h2>
            <ItemActions
              :item="item"
              @delete="deleteItemDialog = true"
              @copy-link="copyLink"
            />
          </div>
        </v-col>
      </v-row>

      <v-row>
        <v-col cols="12" md="8">
          <ItemMedia :item="item" :tags="tagsWithBox" :box="newBox" @draw="addTagWithBox" />
        </v-col>

        <v-col cols="12" md="4">
          <ItemInfo :item="item" class="mb-4" />

          <v-card flat color="grey-lighten-4">
            <v-card-title class="d-flex align-center section-header">
              Tags
              <v-spacer />
              <v-checkbox
                v-model="showAllTags"
                density="compact"
                hide-details
                label="Show all"
                color="grey"
                class="mr-2 show-all-toggle"
              />
              <v-tooltip text="Add Tag" location="top">
                <template #activator="{ props }">
                  <v-btn
                    v-bind="props"
                    icon="mdi-plus"
                    color="orange-darken-2"
                    variant="text"
                    size="small"
                    @click="addTagDialog = true"
                  />
                </template>
              </v-tooltip>
            </v-card-title>
            <v-card-text>
              <div v-if="shownTags.length > 0" class="d-flex flex-wrap gap-2 mt-2">
                <v-chip
                  v-for="tag in shownTags"
                  :key="tag.id"
                  color="primary"
                  variant="flat"
                  size="small"
                  class="mr-2 mb-2"
                >
                  {{ getTagDisplayName(tag.name) }}: {{ parseTagValue(tag.value) }}
                  <v-tooltip text="Filter by tag" location="top">
                    <template #activator="{ props }">
                      <v-icon
                        v-bind="props"
                        end
                        icon="mdi-magnify"
                        size="x-small"
                        class="ml-2 cursor-pointer"
                        @click.stop="filterByTag(tag)"
                      />
                    </template>
                  </v-tooltip>
                  <v-icon
                    end
                    icon="mdi-close"
                    size="x-small"
                    class="ml-2 cursor-pointer"
                    @click.stop="confirmDeleteTag(tag)"
                  />
                </v-chip>
              </div>
              <div v-else class="text-body-medium text-medium-emphasis mt-2">
                No tags for this item.
              </div>
            </v-card-text>
          </v-card>
        </v-col>
      </v-row>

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
        title-class="text-headline-small"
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
    </v-container>

    <div v-else-if="error" class="d-flex justify-center align-center fill-height" style="min-height: 50vh;">
      <v-alert type="error" variant="tonal">
        {{ error }}
      </v-alert>
    </div>

    <div v-else class="d-flex justify-center align-center fill-height" style="min-height: 50vh;">
      <v-progress-circular indeterminate color="primary" size="64" />
    </div>

    <v-snackbar
      v-model="snackbar"
      :timeout="2000"
      color="primary"
      location="top"
    >
      Link copied to clipboard
    </v-snackbar>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { buildTagSearch, parseTagValue } from '~/utils/itemUtils'

const route = useRoute()
const router = useRouter()
const { $carabassa, $notification } = useNuxtApp()
const datasetStore = useDatasetStore()
const { copyItemLink } = useItemActions()

const item = ref(null)
const error = ref(null)
const snackbar = ref(false)

const tagInfos = ref([])
const publicTagInfos = ref([])
const showAllTags = ref(false)

const addTagDialog = ref(false)
const newBox = ref(null) // The region of the photo for the tag that is being added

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

const addTagWithBox = (box) => {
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
    path: `/dataset/${route.params.name}`,
    query: { search: buildTagSearch(getTagDisplayName(tag.name), tag.value) }
  })
}

const copyLink = async () => {
  const copied = await copyItemLink({
    datasetName: route.params.name,
    itemId: item.value.id,
    fallbackUrl: window.location.href
  })
  if (copied) snackbar.value = true
}

const deleteItem = async () => {
  deletingItem.value = true
  try {
    await $carabassa.deleteItem(item.value)
    datasetStore.removeListItem(item.value.id)
    deleteItemDialog.value = false
    router.back()
  } catch (err) {
    console.error('Error deleting item:', err)
    $notification.alert('Failed to delete item: ' + (err.message || 'Unknown error'))
  } finally {
    deletingItem.value = false
  }
}
</script>

<style scoped>
.cursor-pointer {
  cursor: pointer;
}
.show-all-toggle {
  margin-top: 0;
  margin-bottom: 0;
}
.show-all-toggle :deep(.v-label) {
  font-size: 0.75rem;
  color: rgba(0, 0, 0, 0.55);
}
.show-all-toggle :deep(.v-selection-control) {
  opacity: 0.7;
}
.show-all-toggle :deep(.v-selection-control__input) {
  transform: scale(0.85);
}
.show-all-toggle :deep(.v-selection-control__input .v-icon) {
  font-size: 18px;
}
.section-header {
  color: rgba(0, 0, 0, 0.6);
}
.back-btn {
  transition: color 0.2s ease-in-out;
}
.back-btn:hover {
  color: rgb(var(--v-theme-primary)) !important;
}
</style>
