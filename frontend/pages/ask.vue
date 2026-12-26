<template>
  <div>
    <v-container>
      <h2 class="text-headline-small text-orange-darken-4 mt-0 mb-4">
        Ask
      </h2>

      <v-row v-if="!hasDataset">
        <v-col>
          <v-alert
            type="info"
            variant="tonal"
          >
            Select a dataset first.
          </v-alert>
        </v-col>
      </v-row>

      <div v-else>
        <v-row>
          <v-col>
            <v-textarea
              v-model="question"
              label="Ask in your own words"
              placeholder="e.g. Photos of Maria in Barcelona last summer"
              rows="2"
              auto-grow
              variant="outlined"
              color="grey-darken-2"
              :disabled="asking"
              @keydown.enter.exact.prevent="submit"
            />
          </v-col>
        </v-row>

        <v-row>
          <v-col class="d-flex">
            <v-btn
              color="orange-darken-2"
              :loading="asking"
              :disabled="!question.trim() || asking"
              prepend-icon="mdi-comment-question-outline"
              @click="submit"
            >
              Ask
            </v-btn>
          </v-col>
        </v-row>

        <v-row v-if="askError">
          <v-col>
            <v-alert
              type="error"
              variant="tonal"
              closable
              @click:close="askError = null"
            >
              {{ askError }}
            </v-alert>
          </v-col>
        </v-row>

        <v-row v-if="summary">
          <v-col>
            <v-card variant="tonal" color="orange-darken-2">
              <v-card-text>
                <div class="text-body-large">
                  {{ summary }}
                </div>
                <div
                  v-if="search"
                  class="text-body-small text-grey-darken-1 mt-2"
                >
                  search: <code>{{ search }}</code>
                </div>
              </v-card-text>
            </v-card>
          </v-col>
        </v-row>

        <v-row v-if="searched" class="mb-3">
          <v-col class="d-flex align-center">
            <div class="text-body-medium">
              {{ totalItems }} found
            </div>
          </v-col>
        </v-row>

        <ItemList
          :items="items"
          :searched="searched"
          :loading="asking || loading"
          :left-items="leftItems"
          :more-failed="moreFailed"
          @select="viewItem"
          @retry="loadMore"
        />
      </div>
    </v-container>

    <ItemDetailOverlay
      v-model="isViewerOpen"
      :item="viewedItem"
      :has-previous="hasPrevious"
      :has-next="hasNext"
      @previous="viewPrevious"
      @next="viewNext"
    />
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import ItemList from '~/components/ItemList.vue'
import ItemDetailOverlay from '~/components/ItemDetailOverlay.vue'
import { useDatasetStore } from '~/stores/dataset'

const datasetStore = useDatasetStore()
const { $carabassa } = useNuxtApp()

const question = ref('')
const summary = ref('')
const search = ref('')
const asking = ref(false)
const askError = ref(null)

const hasDataset = computed(() => !!datasetStore.dataset)

// The answer brings the first items, and its search gives the next ones
const {
  items, totalItems, searched, loading, moreFailed, leftItems, hasMore, clear, start, loadMore
} = useItemPages((page, size) => $carabassa.getItems(page, size, search.value, 'archiveTime,desc'))

const {
  isViewerOpen, viewedItem, hasPrevious, hasNext, viewItem, viewPrevious, viewNext
} = useItemViewer({ items, hasMore, loadMore })

const submit = async () => {
  if (!question.value.trim() || asking.value || !hasDataset.value) return
  asking.value = true
  askError.value = null
  summary.value = ''
  search.value = ''
  clear()
  try {
    const data = await $carabassa.askItems(question.value.trim())
    summary.value = data.summary || ''
    search.value = data.search || ''
    start(data.items || [], data.totalItems || 0)
  } catch (err) {
    const status = err?.response?.status ?? err?.status
    const message = err?.data?.message ?? err?.response?._data?.message
    if (status === 503) {
      askError.value = 'Natural language search is not configured. Set CARABASSA_LLM_URL and CARABASSA_LLM_MODEL on the backend to enable it.'
    } else if (message) {
      askError.value = message
    } else {
      askError.value = 'The natural language search failed.'
    }
    console.error(err)
  } finally {
    asking.value = false
  }
}
</script>

<style scoped>
:deep(.v-field--focused) .v-field__input::placeholder {
  color: rgb(66, 66, 66);
}
</style>
