import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import DatasetPage from '~/pages/dataset/[name]/index.vue'
import FavoritesPage from '~/pages/favorites.vue'
import { useAuthStore } from '~/stores/auth'
import { useDatasetStore } from '~/stores/dataset'

const DATASET = { id: 7, name: 'holidays' }
const PAGE_SIZE = 24

const makeItem = (id) => ({
  id,
  datasetId: DATASET.id,
  datasetName: DATASET.name,
  filename: `photo-${id}.jpg`,
  format: 'jpg',
  type: 'IMAGE',
  archiveTime: '2019-07-07T10:00:00Z',
  favorite: false,
  tags: []
})

const makeItems = (from, to) => {
  const items = []
  for (let id = from; id <= to; id++) items.push(makeItem(id))
  return items
}

const itemPage = (items, totalElements = items.length, totalPages = 1) => ({
  _embedded: { itemRepresentationList: items },
  page: { size: PAGE_SIZE, totalElements, totalPages, number: 0 }
})

describe('Item list', () => {
  let wrapper
  let carabassa

  const mockTagInfos = () => vi.spyOn(carabassa, 'getTagInfos').mockResolvedValue([])

  const mountDataset = async (route = `/dataset/${DATASET.name}`) => {
    const datasetStore = useDatasetStore()
    datasetStore.dataset = { ...DATASET }
    datasetStore.datasetsLoaded = true
    wrapper = await mountSuspended(DatasetPage, { route, attachTo: document.body })
    return wrapper
  }

  const mountFavorites = async () => {
    wrapper = await mountSuspended(FavoritesPage, { route: '/favorites', attachTo: document.body })
    return wrapper
  }

  const router = () => useRouter()
  const currentQuery = () => router().currentRoute.value.query

  const tile = (id) => wrapper.find(`.v-col[title^="${id} -"]`)
  const shownIds = () => wrapper.findAll('.v-col[title]').map(tile => Number(tile.attributes('title').split(' - ')[0]))

  const activeOverlay = () => document.querySelector('.v-overlay--active')
  const activeDialogButton = (text) => [...document.querySelectorAll('.v-dialog.v-overlay--active .v-btn')]
    .find(button => button.textContent.trim() === text)
  const overlayTitle = () => document.querySelector('.v-overlay--active .overlay-card .v-card-title')?.textContent.trim()

  const typeSearch = async (text) => {
    const input = wrapper.find('#search-input')
    await input.setValue(text)
    await input.trigger('keyup', { key: 'Enter' })
  }

  const pressKey = (key) => window.dispatchEvent(new KeyboardEvent('keydown', { key }))

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    useAuthStore().setSession({ token: 'token', username: 'alice', role: 'USER' })
    useDatasetStore().$reset()
    mockTagInfos()
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    vi.restoreAllMocks()
  })

  describe('opening the dataset', () => {
    it('shows how many items were found', async () => {
      vi.spyOn(carabassa, 'getItems').mockResolvedValue(itemPage(makeItems(1, 3), 3))

      await mountDataset()

      await vi.waitFor(() => expect(wrapper.text()).toContain('3 found'))
      expect(shownIds()).toEqual([1, 2, 3])
    })

    it('asks the server for the search and the order in the URL', async () => {
      const getItems = vi.spyOn(carabassa, 'getItems').mockResolvedValue(itemPage(makeItems(1, 2), 2))

      await mountDataset(`/dataset/${DATASET.name}?search=on:2019-07-07&sort=size,asc`)

      await vi.waitFor(() => expect(wrapper.text()).toContain('2 found'))
      expect(getItems).toHaveBeenCalledWith(0, PAGE_SIZE, 'on:2019-07-07', 'size,asc')
      expect(wrapper.find('#search-input').element.value).toBe('on:2019-07-07')
    })
  })

  describe('searching', () => {
    it('puts the search in the URL, asks for it and shows the new results', async () => {
      const getItems = vi.spyOn(carabassa, 'getItems')
        .mockResolvedValueOnce(itemPage(makeItems(1, 3), 3))
        .mockResolvedValue(itemPage([makeItem(10)], 1))
      await mountDataset()
      await vi.waitFor(() => expect(wrapper.text()).toContain('3 found'))

      await typeSearch('on:2019-07-07')

      await vi.waitFor(() => expect(wrapper.text()).toContain('1 found'))
      expect(currentQuery().search).toBe('on:2019-07-07')
      expect(getItems).toHaveBeenLastCalledWith(0, PAGE_SIZE, 'on:2019-07-07', 'archiveTime,desc')
      expect(shownIds()).toEqual([10])
    })

    it('removes the search from the URL and keeps the order when the search is cleared', async () => {
      const getItems = vi.spyOn(carabassa, 'getItems')
        .mockResolvedValueOnce(itemPage([makeItem(10)], 1))
        .mockResolvedValue(itemPage(makeItems(1, 3), 3))
      await mountDataset(`/dataset/${DATASET.name}?search=on:2019-07-07&sort=size,asc`)
      await vi.waitFor(() => expect(wrapper.text()).toContain('1 found'))

      await wrapper.find('.v-field__clearable .v-icon').trigger('click')

      await vi.waitFor(() => expect(wrapper.text()).toContain('3 found'))
      expect(currentQuery().search).toBeUndefined()
      expect(currentQuery().sort).toBe('size,asc')
      expect(getItems).toHaveBeenLastCalledWith(0, PAGE_SIZE, '', 'size,asc')
      expect(shownIds()).toEqual([1, 2, 3])
    })
  })

  describe('sorting', () => {
    it('asks for the items again in the new order and keeps the search', async () => {
      const getItems = vi.spyOn(carabassa, 'getItems')
        .mockResolvedValueOnce(itemPage(makeItems(1, 3), 3))
        .mockResolvedValue(itemPage(makeItems(1, 3).reverse(), 3))
      await mountDataset(`/dataset/${DATASET.name}?search=on:2019-07-07`)
      await vi.waitFor(() => expect(shownIds()).toEqual([1, 2, 3]))

      await wrapper.find('.mdi-sort-descending').trigger('click')

      await vi.waitFor(() => expect(shownIds()).toEqual([3, 2, 1]))
      expect(getItems).toHaveBeenLastCalledWith(0, PAGE_SIZE, 'on:2019-07-07', 'archiveTime,asc')
      expect(currentQuery()).toMatchObject({ search: 'on:2019-07-07', sort: 'archiveTime,asc' })
    })
  })

  describe('search errors', () => {
    it('shows the message sent by the server', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      const error = Object.assign(new Error('Bad Request'), { data: { message: 'Unknown tag: colour' } })
      vi.spyOn(carabassa, 'getItems').mockRejectedValue(error)

      await mountDataset(`/dataset/${DATASET.name}?search=colour:red`)

      await vi.waitFor(() => expect(wrapper.find('.v-alert').text()).toContain('Unknown tag: colour'))
    })

    it('shows a generic message when the server sends none', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      vi.spyOn(carabassa, 'getItems').mockRejectedValue(new Error('Failed to fetch'))

      await mountDataset()

      await vi.waitFor(() => expect(wrapper.find('.v-alert').text()).toContain('An error occurred while searching.'))
    })
  })

  describe('infinite scroll', () => {
    it('loads the next pages after the current items, without repeating any, and stops at the last page', async () => {
      const getItems = vi.spyOn(carabassa, 'getItems').mockImplementation(async (page) => {
        // The second page repeats item 24, as happens when an item is added while browsing.
        if (page === 0) return itemPage(makeItems(1, 24), 50, 3)
        if (page === 1) return itemPage(makeItems(24, 47), 50, 3)
        return itemPage(makeItems(48, 50), 50, 3)
      })
      await mountDataset()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(24))

      window.dispatchEvent(new Event('scroll'))
      await vi.waitFor(() => expect(shownIds()).toHaveLength(47))
      window.dispatchEvent(new Event('scroll'))
      await vi.waitFor(() => expect(shownIds()).toHaveLength(50))
      window.dispatchEvent(new Event('scroll'))
      await flushPromises()

      expect(shownIds()).toEqual(makeItems(1, 50).map(item => item.id))
      expect(getItems.mock.calls.map(call => call[0])).toEqual([0, 1, 2])
    })
  })

  describe('item overlay', () => {
    it('opens the clicked item', async () => {
      vi.spyOn(carabassa, 'getItems').mockResolvedValue(itemPage(makeItems(1, 3), 3))
      await mountDataset()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(3))

      await tile(2).find('.v-img').trigger('click')

      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-2.jpg'))
    })

    it('changes the item with the next and previous buttons', async () => {
      vi.spyOn(carabassa, 'getItems').mockResolvedValue(itemPage(makeItems(1, 3), 3))
      await mountDataset()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(3))
      await tile(2).find('.v-img').trigger('click')
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-2.jpg'))

      document.querySelector('.v-overlay--active .next-btn').click()
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-3.jpg'))
      expect(document.querySelector('.v-overlay--active .next-btn')).toBeNull()

      document.querySelector('.v-overlay--active .prev-btn').click()
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-2.jpg'))
      document.querySelector('.v-overlay--active .prev-btn').click()
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-1.jpg'))
      expect(document.querySelector('.v-overlay--active .prev-btn')).toBeNull()
    })

    it('changes the item with the arrow keys and closes with Escape', async () => {
      vi.spyOn(carabassa, 'getItems').mockResolvedValue(itemPage(makeItems(1, 3), 3))
      await mountDataset()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(3))
      await tile(1).find('.v-img').trigger('click')
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-1.jpg'))

      pressKey('ArrowRight')
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-2.jpg'))
      pressKey('ArrowLeft')
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-1.jpg'))
      pressKey('Escape')

      await vi.waitFor(() => expect(activeOverlay()).toBeNull())
    })

    it('loads the next page when going past the last loaded item', async () => {
      const getItems = vi.spyOn(carabassa, 'getItems').mockImplementation(async (page) =>
        page === 0 ? itemPage(makeItems(1, 24), 30, 2) : itemPage(makeItems(25, 30), 30, 2))
      await mountDataset()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(24))
      await tile(24).find('.v-img').trigger('click')
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-24.jpg'))

      document.querySelector('.v-overlay--active .next-btn').click()

      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-25.jpg'))
      expect(getItems).toHaveBeenLastCalledWith(1, PAGE_SIZE, '', 'archiveTime,desc')
      expect(shownIds()).toHaveLength(30)
    })
  })

  describe('deleting an item', () => {
    const openDeleteDialog = async () => {
      vi.spyOn(carabassa, 'getItems').mockResolvedValue(itemPage(makeItems(1, 3), 3))
      await mountDataset()
      await vi.waitFor(() => expect(wrapper.text()).toContain('3 found'))

      await tile(2).find('.mdi-delete').trigger('click')

      await vi.waitFor(() => expect(activeOverlay()?.textContent).toContain('Are you sure you want to delete this item?'))
    }

    it('deletes nothing when cancelled', async () => {
      const deleteItem = vi.spyOn(carabassa, 'deleteItem').mockResolvedValue()
      await openDeleteDialog()

      activeDialogButton('Cancel').click()

      await vi.waitFor(() => expect(activeOverlay()).toBeNull())
      expect(deleteItem).not.toHaveBeenCalled()
      expect(shownIds()).toEqual([1, 2, 3])
      expect(wrapper.text()).toContain('3 found')
    })

    it('removes only that item and lowers the count when confirmed', async () => {
      const deleteItem = vi.spyOn(carabassa, 'deleteItem').mockResolvedValue()
      await openDeleteDialog()

      activeDialogButton('Delete').click()

      await vi.waitFor(() => expect(shownIds()).toEqual([1, 3]))
      expect(deleteItem).toHaveBeenCalledTimes(1)
      expect(deleteItem).toHaveBeenCalledWith(expect.objectContaining({ id: 2, datasetId: DATASET.id }))
      expect(wrapper.text()).toContain('2 found')
    })
  })

  describe('deleting several items', () => {
    it('deletes exactly the selected items', async () => {
      vi.spyOn(carabassa, 'getItems').mockResolvedValue(itemPage(makeItems(1, 4), 4))
      const deleteItem = vi.spyOn(carabassa, 'deleteItem').mockResolvedValue()
      await mountDataset()
      await vi.waitFor(() => expect(wrapper.text()).toContain('4 found'))

      await tile(1).find('.selection-overlay').trigger('click')
      await tile(3).find('.selection-overlay').trigger('click')
      const bulkDelete = wrapper.findAll('.v-btn').find(button => button.text() === 'Delete (2)')
      await bulkDelete.trigger('click')
      await vi.waitFor(() => expect(activeOverlay()?.textContent).toContain('Are you sure you want to delete 2 selected items?'))
      activeDialogButton('Delete').click()

      await vi.waitFor(() => expect(shownIds()).toEqual([2, 4]))
      expect(deleteItem.mock.calls.map(([item]) => item.id).sort()).toEqual([1, 3])
      expect(wrapper.text()).toContain('2 found')
    })
  })

  describe('favourites page', () => {
    it('takes an unmarked item off the list and lowers the count', async () => {
      const favorites = makeItems(1, 3).map(item => ({ ...item, favorite: true }))
      vi.spyOn(carabassa, 'getFavorites').mockResolvedValue(itemPage(favorites, 3))
      vi.spyOn(carabassa, 'getItem').mockImplementation(async (item) => ({
        ...item,
        tags: [{ id: 100 + item.id, name: 'favorite', value: 'alice' }]
      }))
      const deleteItemTag = vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue()
      await mountFavorites()
      await vi.waitFor(() => expect(wrapper.text()).toContain('3 found'))

      await tile(2).find('.favorite-overlay').trigger('click')

      await vi.waitFor(() => expect(shownIds()).toEqual([1, 3]))
      expect(deleteItemTag).toHaveBeenCalledWith(expect.objectContaining({ id: 2 }), 102)
      expect(wrapper.text()).toContain('2 found')
    })
  })
})
