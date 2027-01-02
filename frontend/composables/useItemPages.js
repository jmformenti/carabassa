import { computed, onMounted, onUnmounted, ref, watch } from 'vue'

const PAGE_SIZE = 24

// A list of items that grows page by page with the scroll. `load(page, size)` asks the server
// for one page. It can begin with a list that was loaded before. Without the scroll, it only
// grows with `loadMore`.
export const useItemPages = (load, initialList = {}, { withScroll = true } = {}) => {
  const items = ref([...(initialList.items ?? [])])
  const totalItems = ref(initialList.totalItems ?? 0)
  const searched = ref(initialList.searched ?? false)
  const loading = ref(false)
  const moreFailed = ref(false)
  const nextPage = ref(Math.floor(items.value.length / PAGE_SIZE))
  // Changes with every new list, to ignore the answers of the older ones
  let currentList = 0
  let timesRemoved = 0

  const hasMore = computed(() =>
    items.value.length < totalItems.value && nextPage.value * PAGE_SIZE < totalItems.value)
  const leftItems = computed(() => hasMore.value ? totalItems.value - items.value.length : 0)

  // An item comes twice when another one was added while browsing: only the first is kept
  const addPage = (data) => {
    totalItems.value = data.page?.totalElements ?? 0
    const knownIds = new Set(items.value.map(item => item.id))
    const newItems = (data._embedded?.itemRepresentationList ?? []).filter(item => !knownIds.has(item.id))
    items.value.push(...newItems)
    searched.value = true
    return newItems.length > 0
  }

  // Asks for pages until one brings something new or there are no more
  const loadNext = async () => {
    const list = currentList
    loading.value = true
    try {
      let hasNewItems = false
      do {
        const timesRemovedBefore = timesRemoved
        const data = await load(nextPage.value, PAGE_SIZE)
        if (list !== currentList) return
        // something was removed meanwhile, and others may have moved to an earlier page
        if (timesRemoved !== timesRemovedBefore) continue
        hasNewItems = addPage(data)
        nextPage.value++
      } while (!hasNewItems && hasMore.value)
    } catch (err) {
      if (list === currentList) throw err
    } finally {
      if (list === currentList) loading.value = false
    }
  }

  const clear = () => {
    currentList++
    items.value = []
    totalItems.value = 0
    nextPage.value = 0
    searched.value = false
    loading.value = false
    moreFailed.value = false
  }

  const reload = () => {
    clear()
    return loadNext()
  }

  // Begins with items that came in another way: the next pages go on from them
  const start = (firstItems, total) => {
    clear()
    items.value = firstItems
    totalItems.value = total
    nextPage.value = Math.floor(firstItems.length / PAGE_SIZE)
    searched.value = true
  }

  const loadMore = async () => {
    if (loading.value || !hasMore.value) return
    moreFailed.value = false
    try {
      await loadNext()
    } catch (err) {
      console.error('Error loading more items:', err)
      moreFailed.value = true
    }
  }

  // For the items that the server no longer has
  const remove = (ids) => {
    const previousLength = items.value.length
    items.value = items.value.filter(item => !ids.includes(item.id))
    totalItems.value -= previousLength - items.value.length
    // the items that come after them can now be in an earlier page
    timesRemoved++
    nextPage.value = Math.min(nextPage.value, Math.floor(items.value.length / PAGE_SIZE))
  }

  // The body, and not the whole document: Vuetify fixes the document to the size of the window
  // while something is open over the page, as the viewer
  const loadMoreAtTheEnd = () => {
    const isEndInSight = Math.floor(document.body.getBoundingClientRect().bottom) <= window.innerHeight
    if (isEndInSight && !moreFailed.value) loadMore()
  }

  if (withScroll) {
    onMounted(() => window.addEventListener('scroll', loadMoreAtTheEnd))
    onUnmounted(() => window.removeEventListener('scroll', loadMoreAtTheEnd))

    // The end can still be in sight with the new items, and then there is nothing to scroll:
    // in a tall window, or when a page brings only a few
    watch(items, loadMoreAtTheEnd, { deep: 1, flush: 'post' })
  }

  return {
    items, totalItems, searched, loading, moreFailed, leftItems, hasMore, clear, reload, start, loadMore, remove
  }
}
