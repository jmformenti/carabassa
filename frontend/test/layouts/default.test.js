import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import DefaultLayout from '~/layouts/default.vue'
import { useAuthStore } from '~/stores/auth'
import { useDatasetStore } from '~/stores/dataset'

const PHOTOS = { id: 1, name: 'photos' }
const FAMILY = { id: 2, name: 'family' }
const DATASETS = [PHOTOS, FAMILY]

const emptyItemPage = () => ({
  _embedded: { itemRepresentationList: [] },
  page: { size: 24, totalElements: 0, totalPages: 0, number: 0 }
})

describe('Default layout', () => {
  let wrapper
  let carabassa

  const currentPath = () => useRouter().currentRoute.value.path
  const datasetButton = () => wrapper.find('.v-app-bar button[aria-haspopup]')
  const menuItem = (name) => [...document.querySelectorAll('.v-overlay--active .v-list-item')]
    .find(item => item.textContent.trim() === name)

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    useAuthStore().setSession({ token: 'token', username: 'alice', role: 'USER' })
    useDatasetStore().$reset()
    vi.spyOn(carabassa, 'getDatasets').mockResolvedValue(DATASETS)
    vi.spyOn(carabassa, 'getDatasetByName').mockImplementation(async (name) => {
      const dataset = DATASETS.find(d => d.name === name)
      if (!dataset) throw new Error('Not found')
      return { ...dataset }
    })
    vi.spyOn(carabassa, 'getTagInfos').mockResolvedValue([])
    vi.spyOn(carabassa, 'getItems').mockResolvedValue(emptyItemPage())
    vi.spyOn(carabassa, 'getMyTokens').mockResolvedValue([])
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    vi.restoreAllMocks()
  })

  it('opens the dataset chosen in the top bar menu', async () => {
    wrapper = await mountSuspended(DefaultLayout, { route: '/dataset/photos', attachTo: document.body })
    await vi.waitFor(() => expect(datasetButton().exists()).toBe(true))
    expect(datasetButton().text()).toBe('photos')

    await datasetButton().trigger('click')
    await vi.waitFor(() => expect(menuItem('family')).toBeTruthy())
    menuItem('family').click()

    await vi.waitFor(() => expect(currentPath()).toBe('/dataset/family'))
    await vi.waitFor(() => expect(datasetButton().text()).toBe('family'))
  })

  it('asks for the datasets once', async () => {
    wrapper = await mountSuspended(DefaultLayout, { route: '/dataset/photos', attachTo: document.body })
    await vi.waitFor(() => expect(datasetButton().exists()).toBe(true))
    await flushPromises()

    expect(carabassa.getDatasets).toHaveBeenCalledTimes(1)
    expect(carabassa.getItems).toHaveBeenCalledTimes(1)
  })

  describe('with a default dataset', () => {
    beforeEach(() => {
      useAuthStore().setSession({ token: 'token', username: 'alice', role: 'USER', defaultDataset: 'family' })
    })

    it.each(['/user', '/ask'])('stays in %s when it is reloaded, with that dataset chosen', async (route) => {
      const openedPages = []
      const stopWatching = useRouter().beforeEach((to) => { openedPages.push(to.path) })
      wrapper = await mountSuspended(DefaultLayout, { route, attachTo: document.body })
      await vi.waitFor(() => expect(useDatasetStore().datasetsLoaded).toBe(true))
      await flushPromises()
      stopWatching()

      expect(openedPages).toEqual([route])
      expect(useDatasetStore().dataset).toEqual(FAMILY)
    })

    it('opens it from the index page', async () => {
      wrapper = await mountSuspended(DefaultLayout, { route: '/', attachTo: document.body })

      await vi.waitFor(() => expect(currentPath()).toBe('/dataset/family'))
      await vi.waitFor(() => expect(datasetButton().text()).toBe('family'))
    })
  })
})
