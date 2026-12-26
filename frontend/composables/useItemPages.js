import { computed, ref } from 'vue'

const PAGE_SIZE = 24

// A list of items that grows page by page. `load(page, size)` asks the server for one page.
// It can start with the items of a list that was loaded before.
export const useItemPages = (load, { items: initialItems = [], totalItems: initialTotal = 0 } = {}) => {
  const items = ref([...initialItems])
  const totalItems = ref(initialTotal)
  const loading = ref(false)
  const moreFailed = ref(false)
  const nextPage = ref(Math.floor(initialItems.length / PAGE_SIZE))
  // Changes with every new list, to ignore the answers of the older ones
  let currentList = 0

  const hasMore = computed(() =>
    items.value.length < totalItems.value && nextPage.value * PAGE_SIZE < totalItems.value)
  const leftItems = computed(() => hasMore.value ? totalItems.value - items.value.length : 0)

  // An item comes twice when another one was added while browsing: only the first is kept
  const addPage = (data) => {
    totalItems.value = data.page?.totalElements ?? 0
    const knownIds = new Set(items.value.map(item => item.id))
    const newItems = (data._embedded?.itemRepresentationList ?? []).filter(item => !knownIds.has(item.id))
    items.value.push(...newItems)
    return newItems.length > 0
  }

  // Asks for pages until one brings something new or there are no more.
  // Returns false if another list was asked for meanwhile.
  const loadNext = async () => {
    const list = currentList
    loading.value = true
    try {
      let hasNewItems
      do {
        const data = await load(nextPage.value, PAGE_SIZE)
        if (list !== currentList) return false
        hasNewItems = addPage(data)
        nextPage.value++
      } while (!hasNewItems && hasMore.value)
      return true
    } catch (err) {
      if (list !== currentList) return false
      throw err
    } finally {
      if (list === currentList) loading.value = false
    }
  }

  const clear = () => {
    currentList++
    items.value = []
    totalItems.value = 0
    nextPage.value = 0
    loading.value = false
    moreFailed.value = false
  }

  const reload = () => {
    clear()
    return loadNext()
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
    // the items that come after them are now in an earlier page
    nextPage.value = Math.min(nextPage.value, Math.floor(items.value.length / PAGE_SIZE))
  }

  return { items, totalItems, loading, moreFailed, leftItems, hasMore, clear, reload, loadMore, remove }
}
