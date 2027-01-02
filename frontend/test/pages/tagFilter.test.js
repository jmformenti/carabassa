import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { RouterLink } from 'vue-router'
import DefaultLayout from '~/layouts/default.vue'
import { useAuthStore } from '~/stores/auth'
import { useDatasetStore } from '~/stores/dataset'

const DATASET = { id: 3, name: 'test' }
const PAGE_SIZE = 24

const TAG_INFOS = [
  { tagName: 'place', alias: null, type: 'STRING', description: '' },
  { tagName: 'race', alias: 'race name', type: 'STRING', description: '' },
  { tagName: 'day', alias: null, type: 'DATE', description: '' },
  { tagName: 'title', alias: null, type: 'STRING', description: '' }
]

const TAGS = [
  { id: 11, name: 'place', value: 'Barcelona' },
  { id: 12, name: 'race', value: 'Cursa de les Aixetes' },
  { id: 13, name: 'day', value: '2025-04-06T00:00:00Z' },
  { id: 14, name: 'title', value: 'the "old" town' }
]

const makeItem = (id) => ({
  id,
  datasetId: DATASET.id,
  datasetName: DATASET.name,
  filename: `photo-${id}.jpg`,
  format: 'jpg',
  type: 'IMAGE',
  size: 2048,
  archiveTime: '2019-07-07T10:00:00Z',
  creation: '2019-07-07T10:00:00Z',
  favorite: false,
  tags: TAGS
})

const itemPage = (ids) => ({
  _embedded: { itemRepresentationList: ids.map(makeItem) },
  page: { size: PAGE_SIZE, totalElements: ids.length, totalPages: 1, number: 0 }
})

// What the server answers for each search: all the items without a search.
const ITEMS_BY_SEARCH = {
  '': [1, 2, 3, 4],
  'place:Barcelona': [1, 2],
  '"race name":"Cursa de les Aixetes"': [2],
  'day:2025-04-06': [3],
  'place:Girona': [4],
  'title:"the \\"old\\" town"': [1, 4]
}

describe('Filtering the list by a tag of an item', () => {
  let wrapper
  let carabassa
  let getItems

  const router = () => useRouter()
  const currentRoute = () => router().currentRoute.value

  const shownIds = () => wrapper.findAll('.item-tile').map(tile => Number(tile.attributes('data-id')))
  const searchBox = () => wrapper.find('#search-input').element.value
  const lastSearch = () => getItems.mock.lastCall[2]

  const openList = async (search) => {
    const route = search ? `/dataset/${DATASET.name}?search=${encodeURIComponent(search)}` : `/dataset/${DATASET.name}`
    wrapper = await mountSuspended(DefaultLayout, {
      route,
      attachTo: document.body,
      global: { components: { RouterLink } } // the one of the test tools does not open anything
    })
    await vi.waitFor(() => expect(shownIds()).toEqual(ITEMS_BY_SEARCH[search ?? '']))
  }

  const openItem = async (id) => {
    const tile = wrapper.find(`.item-tile[data-id="${id}"]`)
    await tile.find('a[aria-label="Details"]').trigger('click')
    await vi.waitFor(() => expect(currentRoute().path).toBe(`/dataset/${DATASET.name}/item/${id}`))
    await vi.waitFor(() => expect(wrapper.find('h2').text()).toBe(`photo-${id}.jpg`))
  }

  const tagChip = (label) => wrapper.findAll('.v-chip').find(chip => chip.text().trim().startsWith(`${label}:`))

  const filterByTag = async (label) => {
    await vi.waitFor(() => expect(tagChip(label)).toBeTruthy())
    await tagChip(label).find('.mdi-magnify').trigger('click')
    await vi.waitFor(() => expect(currentRoute().path).toBe(`/dataset/${DATASET.name}`))
  }

  const expectFilteredBy = async (search) => {
    await vi.waitFor(() => expect(shownIds()).toEqual(ITEMS_BY_SEARCH[search]))
    expect(lastSearch()).toBe(search)
    expect(currentRoute().query.search).toBe(search)
    expect(searchBox()).toBe(search)
  }

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    useAuthStore().setSession({ token: 'token', username: 'alice', role: 'USER' })
    useDatasetStore().$reset()
    vi.spyOn(carabassa, 'getDatasets').mockResolvedValue([DATASET])
    vi.spyOn(carabassa, 'getDatasetByName').mockResolvedValue({ ...DATASET })
    vi.spyOn(carabassa, 'getTagInfos').mockResolvedValue(TAG_INFOS)
    vi.spyOn(carabassa, 'getPublicTagInfos').mockResolvedValue(TAG_INFOS)
    vi.spyOn(carabassa, 'getItemTagValues').mockResolvedValue([])
    vi.spyOn(carabassa, 'getItem').mockImplementation(async ({ id }) => makeItem(Number(id)))
    getItems = vi.spyOn(carabassa, 'getItems').mockImplementation(async (page, size, search) => itemPage(ITEMS_BY_SEARCH[search || ''] ?? []))
  })

  afterEach(async () => {
    wrapper?.unmount()
    wrapper = undefined
    vi.restoreAllMocks()
    await router().replace('/')
  })

  it('shows the items with the tag when its magnifier is clicked', async () => {
    await openList()
    await openItem(1)

    await filterByTag('place')

    await expectFilteredBy('place:Barcelona')
  })

  it('searches by the alias and quotes the name and the value that have spaces', async () => {
    await openList()
    await openItem(2)

    await filterByTag('race name')

    await expectFilteredBy('"race name":"Cursa de les Aixetes"')
  })

  it('searches a date tag by its day', async () => {
    await openList()
    await openItem(3)

    await filterByTag('day')

    await expectFilteredBy('day:2025-04-06')
  })

  it('finds a value that contains quotes', async () => {
    await openList()
    await openItem(1)

    await filterByTag('title')

    await expectFilteredBy('title:"the \\"old\\" town"')
  })

  it('replaces the search of the list that the item was opened from', async () => {
    await openList('place:Girona')
    await openItem(4)

    await filterByTag('place')

    await expectFilteredBy('place:Barcelona')
  })

  it('shows all the items when the list is opened without a search after a filtered list', async () => {
    await openList('place:Barcelona')
    await openItem(1)

    await navigateTo(`/dataset/${DATASET.name}`)

    await vi.waitFor(() => expect(shownIds()).toEqual(ITEMS_BY_SEARCH['']))
    expect(lastSearch()).toBe('')
    expect(currentRoute().query.search).toBeUndefined()
    expect(searchBox()).toBe('')
  })

  it('shows the same items without asking the server again when going back from an item', async () => {
    await openList('place:Barcelona')
    await openItem(1)
    const requests = getItems.mock.calls.length

    await wrapper.find('.back-btn').trigger('click')

    await vi.waitFor(() => expect(currentRoute().path).toBe(`/dataset/${DATASET.name}`))
    await vi.waitFor(() => expect(shownIds()).toEqual(ITEMS_BY_SEARCH['place:Barcelona']))
    await flushPromises()
    expect(getItems.mock.calls.length).toBe(requests)
    expect(searchBox()).toBe('place:Barcelona')
  })
})
