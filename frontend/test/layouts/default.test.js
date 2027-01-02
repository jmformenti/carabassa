import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { RouterLink } from 'vue-router'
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

  // With the real links: the ones of the test tools do not open anything
  const mountLayout = (route) => mountSuspended(DefaultLayout, {
    route,
    attachTo: document.body,
    global: { components: { RouterLink } }
  })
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

  afterEach(async () => {
    wrapper?.unmount()
    wrapper = undefined
    vi.restoreAllMocks()
    await useRouter().replace('/login')
  })

  it('opens the dataset chosen in the top bar menu', async () => {
    wrapper = await mountLayout('/dataset/photos')
    await vi.waitFor(() => expect(datasetButton().exists()).toBe(true))
    expect(datasetButton().text()).toBe('photos')

    await datasetButton().trigger('click')
    await vi.waitFor(() => expect(menuItem('family')).toBeTruthy())
    menuItem('family').click()

    await vi.waitFor(() => expect(currentPath()).toBe('/dataset/family'))
    await vi.waitFor(() => expect(datasetButton().text()).toBe('family'))
  })

  it('asks for the datasets once', async () => {
    wrapper = await mountLayout('/dataset/photos')
    await vi.waitFor(() => expect(datasetButton().exists()).toBe(true))
    await flushPromises()

    expect(carabassa.getDatasets).toHaveBeenCalledTimes(1)
    expect(carabassa.getItems).toHaveBeenCalledTimes(1)
  })

  it('goes to the other pages with the bar at the bottom', async () => {
    vi.spyOn(carabassa, 'getFavorites').mockResolvedValue(emptyItemPage())
    wrapper = await mountLayout('/dataset/family')
    const button = (name) => wrapper.findAll('.v-bottom-navigation .v-btn').find(button => button.text() === name)
    await vi.waitFor(() => expect(datasetButton().text()).toBe('family'))
    expect(button('Photos').classes()).toContain('v-btn--active')

    await button('Favorites').trigger('click')
    await vi.waitFor(() => expect(currentPath()).toBe('/favorites'))
    expect(button('Photos').classes()).not.toContain('v-btn--active')
    expect(wrapper.find('.dataset-button').exists()).toBe(false)

    await button('Photos').trigger('click')
    await vi.waitFor(() => expect(currentPath()).toBe('/dataset/family'))
  })

  describe('on a computer', () => {
    const { innerWidth } = window
    const resizeTo = (width) => window.happyDOM.setViewport({ width })
    const sideMenu = () => wrapper.find('.v-navigation-drawer')
    const sideItem = (name) => sideMenu().findAll('.v-list-item').find(item => item.text() === name)

    beforeEach(() => resizeTo(1440))
    afterEach(() => resizeTo(innerWidth))

    it('has the datasets and the pages always in sight, in the side menu', async () => {
      wrapper = await mountLayout('/dataset/photos')
      await vi.waitFor(() => expect(sideItem('photos')).toBeTruthy())
      expect(wrapper.find('.v-app-bar').exists()).toBe(false)
      expect(wrapper.find('.v-bottom-navigation').exists()).toBe(false)
      expect(sideItem('photos').classes()).toContain('v-list-item--active')

      await sideItem('family').trigger('click')
      await vi.waitFor(() => expect(currentPath()).toBe('/dataset/family'))
      await vi.waitFor(() => expect(sideItem('family').classes()).toContain('v-list-item--active'))
      expect(sideItem('photos').classes()).not.toContain('v-list-item--active')

      await sideItem('Ask').trigger('click')
      await vi.waitFor(() => expect(currentPath()).toBe('/ask'))
    })
  })

  describe('the menu of the account', () => {
    const openMenu = async () => {
      await wrapper.find('[aria-label="Account of alice"]').trigger('click')
      await vi.waitFor(() => expect(menuItem('Logout')).toBeTruthy())
    }

    it('logs out', async () => {
      wrapper = await mountLayout('/user')
      await openMenu()

      menuItem('Logout').click()

      await vi.waitFor(() => expect(currentPath()).toBe('/login'))
      expect(useAuthStore().isAuthenticated).toBe(false)
    })

    it('has the users only for an administrator', async () => {
      wrapper = await mountLayout('/user')
      await openMenu()
      expect(menuItem('Users')).toBeUndefined()

      useAuthStore().setSession({ token: 'token', username: 'alice', role: 'ADMIN' })

      await vi.waitFor(() => expect(menuItem('Users')).toBeTruthy())
    })

    it('changes the theme, and the browser remembers it', async () => {
      wrapper = await mountLayout('/user')
      const theme = () => wrapper.find('.v-application').classes().find(name => name.startsWith('v-theme--'))
      const choose = (name) => document.querySelector(`.v-overlay--active .v-btn[aria-label="${name}"]`).click()
      const menuText = () => document.querySelector('.v-overlay--active').textContent
      await openMenu()
      expect(menuText()).toContain('Same as device')

      choose('Always dark')
      await vi.waitFor(() => expect(theme()).toBe('v-theme--dark'))
      expect(menuText()).toContain('Always dark')
      await vi.waitFor(() => expect(readThemeChoice()).toBe('dark'))

      choose('Always light')
      await vi.waitFor(() => expect(theme()).toBe('v-theme--light'))
      await vi.waitFor(() => expect(readThemeChoice()).toBe('light'))
    })
  })

  describe('with a default dataset', () => {
    beforeEach(() => {
      useAuthStore().setSession({ token: 'token', username: 'alice', role: 'USER', defaultDataset: 'family' })
    })

    it.each(['/user', '/ask'])('stays in %s when it is reloaded, with that dataset chosen', async (route) => {
      const openedPages = []
      const stopWatching = useRouter().beforeEach((to) => { openedPages.push(to.path) })
      wrapper = await mountLayout(route)
      await vi.waitFor(() => expect(useDatasetStore().datasetsLoaded).toBe(true))
      await flushPromises()
      stopWatching()

      expect(openedPages).toEqual([route])
      expect(useDatasetStore().dataset).toEqual(FAMILY)
    })

    it('opens it from the index page', async () => {
      wrapper = await mountLayout('/')

      await vi.waitFor(() => expect(currentPath()).toBe('/dataset/family'))
      await vi.waitFor(() => expect(datasetButton().text()).toBe('family'))
    })
  })
})
