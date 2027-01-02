<template>
  <div class="ask-page">
    <h2 class="text-headline-small mb-4">Ask</h2>

    <v-alert v-if="!hasDataset" type="info">Select a dataset first.</v-alert>

    <template v-else>
      <div class="ask-form">
        <v-textarea
          v-model="question"
          label="Ask in your own words"
          placeholder="e.g. Photos of Maria in Barcelona last summer"
          rows="2"
          auto-grow
          hide-details
          :disabled="asking"
          @keydown.enter.exact.prevent="submit"
        />
        <v-btn
          color="primary"
          variant="flat"
          :loading="asking"
          :disabled="!question.trim() || asking"
          prepend-icon="mdi-comment-question-outline"
          @click="submit"
        >
          Ask
        </v-btn>

        <v-alert
          v-if="askError"
          type="error"
          closable
          class="align-self-stretch"
          @click:close="askError = null"
        >
          {{ askError }}
        </v-alert>

        <v-card v-if="summary" variant="flat" color="surface-light" class="align-self-stretch">
          <v-card-text>
            <div class="text-body-large">{{ summary }}</div>
            <div v-if="search" class="text-body-medium text-medium-emphasis mt-2">
              search: <code>{{ search }}</code>
            </div>
          </v-card-text>
        </v-card>
      </div>

      <div v-if="searched" class="text-body-medium text-medium-emphasis mb-3">{{ totalItems }} found</div>

      <ItemList
        :items="items"
        date-field="archiveTime"
        :loading="asking || loading"
        :left-items="leftItems"
        :more-failed="moreFailed"
        @select="viewItem"
        @retry="loadMore"
      />
    </template>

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

useHead({ title: 'Ask' })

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
.ask-page {
  --page-padding: 24px;
  padding: 16px var(--page-padding) 24px;
}
.ask-form {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 16px;
  max-width: 800px;
  margin-bottom: 24px;
}
.ask-form > .v-textarea {
  flex: none;
  width: 100%;
}
@media (max-width: 599px) {
  .ask-page {
    --page-padding: 12px;
  }
}
</style>
