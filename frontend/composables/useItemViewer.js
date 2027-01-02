import { computed, onUnmounted, ref, watch } from 'vue'

// The item opened over a list of `useItemPages`, and how to go from one to another
export const useItemViewer = ({ items, hasMore, loadMore }) => {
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
    if (index.value === items.value.length - 1) await loadMore()
    if (index.value < items.value.length - 1) viewedItem.value = items.value[index.value + 1]
  }

  // Before an item is taken out of the list: the viewer goes on with the one that comes after it
  const leaveItem = (item) => {
    if (viewedItem.value !== item) return
    const neighbour = items.value[index.value + 1] ?? items.value[index.value - 1]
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

  return { isViewerOpen, viewedItem, hasPrevious, hasNext, viewItem, viewPrevious, viewNext, leaveItem }
}
