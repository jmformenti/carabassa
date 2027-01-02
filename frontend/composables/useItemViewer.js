import { computed, onUnmounted, ref, watch } from 'vue'

// The item opened over a list of `useItemPages`, and how to go from one to another
export const useItemViewer = ({ items, hasMore, loadMore, remove }) => {
  const isViewerOpen = ref(false)
  const viewedItem = ref(null)

  const index = computed(() => items.value.indexOf(viewedItem.value))
  const hasPrevious = computed(() => index.value > 0)
  const hasNext = computed(() => index.value < items.value.length - 1 || hasMore.value)

  const viewItem = (item) => {
    viewedItem.value = item
    isViewerOpen.value = true
  }

  const viewPrevious = () => {
    if (hasPrevious.value) viewedItem.value = items.value[index.value - 1]
  }

  const viewNext = async () => {
    const item = viewedItem.value
    if (index.value === items.value.length - 1) await loadMore()
    // the user may have gone to another one while more were loading
    if (viewedItem.value !== item || index.value === -1) return
    viewedItem.value = items.value[index.value + 1] ?? item
  }

  // Takes an item out of the list: the viewer goes on with the one that comes after it
  const removeItem = async (item) => {
    const isViewed = viewedItem.value === item
    const position = index.value
    remove([item.id])
    if (!isViewed) return
    // the one that comes after it may not be loaded yet
    if (position === items.value.length) await loadMore()
    const neighbour = items.value[position] ?? items.value.at(-1)
    if (neighbour) viewedItem.value = neighbour
    else isViewerOpen.value = false
  }

  // Vuetify already closes it with Escape
  const onKeyDown = ({ key, altKey, ctrlKey, metaKey }) => {
    // with Alt or Cmd, the arrows are the ones of the browser to go back and forward
    if (altKey || ctrlKey || metaKey) return
    // something is asked over the viewer, as before deleting the item
    if (document.querySelectorAll('.v-dialog.v-overlay--active').length > 1) return
    if (key === 'ArrowLeft') viewPrevious()
    if (key === 'ArrowRight') viewNext()
  }

  watch(isViewerOpen, (isOpen) => {
    if (isOpen) window.addEventListener('keydown', onKeyDown)
    else window.removeEventListener('keydown', onKeyDown)
  })
  onUnmounted(() => window.removeEventListener('keydown', onKeyDown))

  return { isViewerOpen, viewedItem, hasPrevious, hasNext, viewItem, viewPrevious, viewNext, removeItem }
}
