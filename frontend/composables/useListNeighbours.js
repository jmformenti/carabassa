import { computed, onMounted, onUnmounted } from 'vue'
import { getItemPath } from '~/utils/itemUtils'

// From the page of an item, the way to the ones before and after it in the last list
export const useListNeighbours = () => {
  const { $carabassa, $notification } = useNuxtApp()
  const route = useRoute()
  const router = useRouter()
  const datasetStore = useDatasetStore()

  const { isFavorites, searchString, sort } = datasetStore.listState
  const { items, totalItems, hasMore, moreFailed, loadMore } = useItemPages(
    (page, size) => isFavorites
      ? $carabassa.getFavorites(page, size, sort)
      : $carabassa.getItems(page, size, searchString, sort),
    datasetStore.listState,
    { withScroll: false }
  )

  const index = computed(() => items.value.findIndex(({ id }) => String(id) === String(route.params.id)))
  const isInList = computed(() => index.value !== -1)
  const hasPrevious = computed(() => index.value > 0)
  const hasNext = computed(() => isInList.value && (index.value < items.value.length - 1 || hasMore.value))

  // It takes the place of this page, so that going back is going to the list
  const open = (item) => router.replace(getItemPath(item))

  const openPrevious = () => {
    if (hasPrevious.value) open(items.value[index.value - 1])
  }

  const openNext = async () => {
    if (!hasNext.value) return
    if (index.value === items.value.length - 1) {
      await loadMore()
      // The list also has them when the user goes back to it, if it does not have to load again
      if (datasetStore.listState.items.length > 0) {
        datasetStore.setListState({ items: [...items.value], totalItems: totalItems.value })
      }
    }
    const next = items.value[index.value + 1]
    if (next) open(next)
    else if (moreFailed.value) $notification.alert('Could not load the next one')
  }

  const onKeyDown = ({ key, target, altKey, ctrlKey, metaKey }) => {
    // with Alt or Cmd, the arrows are the ones of the browser to go back and forward
    if (altKey || ctrlKey || metaKey || target.closest?.('input, textarea, video, .v-overlay')) return
    if (key === 'ArrowLeft') openPrevious()
    if (key === 'ArrowRight') openNext()
  }
  onMounted(() => window.addEventListener('keydown', onKeyDown))
  onUnmounted(() => window.removeEventListener('keydown', onKeyDown))

  return { index, totalItems, isInList, hasPrevious, hasNext, openPrevious, openNext }
}
