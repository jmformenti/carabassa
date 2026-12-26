import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import ItemDetailPage from '~/pages/dataset/[name]/item/[id].vue'
import DatasetPage from '~/pages/dataset/[name]/index.vue'
import { useAuthStore } from '~/stores/auth'
import { useDatasetStore } from '~/stores/dataset'

const DATASET = { id: 3, name: 'test' }
const ROUTE = `/dataset/${DATASET.name}/item/6`

const TAG_INFOS = [
  { tagName: 'place', alias: null, type: 'STRING', description: '' },
  { tagName: 'race.km', alias: 'km', type: 'LONG', description: 'Kilometres run' }
]

const makeItem = (tags = []) => ({
  id: 6,
  datasetId: DATASET.id,
  datasetName: DATASET.name,
  filename: 'marathon.jpg',
  format: 'jpg',
  type: 'IMAGE',
  size: 2048,
  archiveTime: '2019-07-07T10:00:00Z',
  creation: '2020-01-02T08:30:00Z',
  tags
})

const BASE_TAGS = [
  { id: 11, name: 'race.km', value: 42 },
  { id: 12, name: 'place', value: 'Barcelona' },
  { id: 13, name: 'meta.camera', value: 'Nikon' }
]

describe('Item detail page', () => {
  let wrapper
  let carabassa

  const mountPage = async () => {
    wrapper = await mountSuspended(ItemDetailPage, { route: ROUTE, attachTo: document.body })
    return wrapper
  }

  const mountWithItem = async (item = makeItem(BASE_TAGS)) => {
    const getItem = vi.spyOn(carabassa, 'getItem').mockResolvedValue(item)
    await mountPage()
    await vi.waitFor(() => expect(wrapper.text()).toContain(item.filename))
    return getItem
  }

  const infoRows = () => wrapper.findAll('.info-list .v-list-item').map(row => row.text().trim())
  const tagChips = () => wrapper.findAll('.v-chip').map(chip => chip.text().trim())

  const activeDialog = () => [...document.querySelectorAll('.v-dialog.v-overlay--active')].pop()
  const dialogButton = (text) => [...(activeDialog()?.querySelectorAll('.v-btn') ?? [])]
    .find(button => button.textContent.trim() === text)
  const dialogField = (label) => [...activeDialog().querySelectorAll('.v-input')]
    .find(input => input.querySelector('.v-label')?.textContent.trim() === label)
  const dialogInput = (label) => dialogField(label).querySelector('input:not([type="hidden"])')

  const menuOption = (text) => [...document.querySelectorAll('.v-menu.v-overlay--active .v-list-item')]
    .find(option => option.querySelector('.v-list-item-title')?.textContent.trim() === text)

  const typeInto = async (label, text) => {
    const input = dialogInput(label)
    input.value = text
    input.dispatchEvent(new Event('input'))
    await flushPromises()
  }

  const choose = async (label, option) => {
    dialogField(label).querySelector('.v-field').dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    await vi.waitFor(() => expect(menuOption(option)).toBeTruthy())
    menuOption(option).click()
    await flushPromises()
  }

  const openAddTagDialog = async () => {
    await wrapper.find('.mdi-plus').trigger('click')
    await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('Add Tag'))
  }

  const notification = () => document.querySelector('#awn-toast-container')?.textContent ?? ''
  const toastIcon = (type) => document.querySelector(`#awn-toast-container .awn-toast-${type} .awn-toast-icon i`)

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    useAuthStore().setSession({ token: 'token', username: 'alice', role: 'USER' })
    useDatasetStore().$reset()
    vi.spyOn(carabassa, 'getDatasetByName').mockResolvedValue({ ...DATASET })
    vi.spyOn(carabassa, 'getTagInfos').mockResolvedValue(TAG_INFOS)
    vi.spyOn(carabassa, 'getPublicTagInfos').mockResolvedValue(TAG_INFOS)
    vi.spyOn(carabassa, 'getItemTagValues').mockResolvedValue([])
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    document.querySelector('#awn-toast-container')?.remove()
    vi.restoreAllMocks()
  })

  describe('showing the item', () => {
    it('shows the name, information and tags, with the alias of a tag when it has one', async () => {
      const getItem = await mountWithItem()

      expect(getItem).toHaveBeenCalledWith({ id: '6', datasetId: DATASET.id })
      expect(wrapper.find('h2').text()).toBe('marathon.jpg')
      // Dates are shown in the browser's locale, so only their years are checked.
      expect(infoRows()).toEqual([expect.stringContaining('2019'), expect.stringContaining('2020'), 'IMAGE', 'jpg', '2 KB'])
      await vi.waitFor(() => expect(tagChips()).toEqual(['km: 42', 'place: Barcelona']))
    })

    it('shows an error when the item cannot be loaded', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      vi.spyOn(carabassa, 'getItem').mockRejectedValue(new Error('Not Found'))

      await mountPage()

      await vi.waitFor(() => expect(wrapper.find('.v-alert').text()).toContain('Failed to load item details.'))
    })
  })

  describe('hidden tags', () => {
    it('hides the tags starting with meta. until Show all is on', async () => {
      await mountWithItem()
      await vi.waitFor(() => expect(tagChips()).toEqual(['km: 42', 'place: Barcelona']))

      await wrapper.find('.show-all-toggle input').setValue(true)

      await vi.waitFor(() => expect(tagChips()).toEqual(['km: 42', 'place: Barcelona', 'meta.camera: Nikon']))
    })
  })

  describe('adding a tag', () => {
    it('shows the description of a tag name in the list of names', async () => {
      await mountWithItem()
      await openAddTagDialog()

      dialogField('Name').querySelector('.v-field').dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))

      await vi.waitFor(() => expect(menuOption('km')?.querySelector('.v-list-item-subtitle')?.textContent.trim())
        .toBe('Kilometres run'))
    })

    it('sends the real name, the value and the fixed type of the chosen tag, then shows it', async () => {
      const added = { id: 14, name: 'race.km', value: 10 }
      const getItem = await mountWithItem(makeItem([BASE_TAGS[1]]))
      getItem.mockResolvedValue(makeItem([BASE_TAGS[1], added]))
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      await openAddTagDialog()

      await choose('Name', 'km')
      await typeInto('Value', '10')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(tagChips()).toEqual(['place: Barcelona', 'km: 10']))
      expect(addItemTag).toHaveBeenCalledTimes(1)
      expect(addItemTag).toHaveBeenCalledWith(expect.objectContaining({ id: 6 }), { name: 'race.km', value: 10, type: 'LONG' })
    })

    it('sends the real name when the alias of a tag is typed', async () => {
      await mountWithItem()
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      await openAddTagDialog()

      await typeInto('Name', 'km')
      await typeInto('Value', '10')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(addItemTag).toHaveBeenCalledTimes(1))
      expect(addItemTag).toHaveBeenCalledWith(expect.objectContaining({ id: 6 }), { name: 'race.km', value: 10, type: 'LONG' })
    })

    it.each([
      ['LONG', '10', 10],
      ['DOUBLE', '10.5', 10.5]
    ])('sends %s for a free Number tag typed as %s', async (type, typed, value) => {
      await mountWithItem()
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      await openAddTagDialog()

      await typeInto('Name', 'distance')
      await choose('Type', 'Number')
      await typeInto('Value', typed)
      dialogButton('Save').click()

      await vi.waitFor(() => expect(addItemTag).toHaveBeenCalledTimes(1))
      expect(addItemTag).toHaveBeenCalledWith(expect.objectContaining({ id: 6 }), { name: 'distance', value, type })
    })

    it('sends nothing when the value is missing', async () => {
      await mountWithItem()
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      await openAddTagDialog()

      await typeInto('Name', 'distance')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(activeDialog().textContent).toContain('Required.'))
      expect(addItemTag).not.toHaveBeenCalled()
    })

    it('sends nothing when a number has text', async () => {
      await mountWithItem()
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      await openAddTagDialog()

      await typeInto('Name', 'distance')
      await choose('Type', 'Number')
      await typeInto('Value', '10 km')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(activeDialog().textContent).toContain('Must be a number.'))
      expect(addItemTag).not.toHaveBeenCalled()
    })

    it('shows the reason when adding fails', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      await mountWithItem()
      vi.spyOn(carabassa, 'addItemTag').mockRejectedValue(new Error('Tag already exists'))
      await openAddTagDialog()

      await typeInto('Name', 'finisher')
      await typeInto('Value', 'yes')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(notification()).toContain('Failed to add tag: Tag already exists'))
      expect(toastIcon('alert').classList).toContain('mdi')
      expect(toastIcon('alert').classList).toContain('mdi-alert')
    })
  })

  describe('deleting a tag', () => {
    const openDeleteTagDialog = async () => {
      await vi.waitFor(() => expect(tagChips()).toEqual(['km: 42', 'place: Barcelona']))
      const chip = wrapper.findAll('.v-chip').find(c => c.text().startsWith('place'))
      await chip.find('.mdi-close').trigger('click')
      await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('Are you sure you want to delete the tag place?'))
    }

    it('deletes nothing when cancelled', async () => {
      await mountWithItem()
      const deleteItemTag = vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue()
      await openDeleteTagDialog()

      dialogButton('Cancel').click()

      await vi.waitFor(() => expect(activeDialog()).toBeUndefined())
      expect(deleteItemTag).not.toHaveBeenCalled()
      expect(tagChips()).toEqual(['km: 42', 'place: Barcelona'])
    })

    it('removes that tag when confirmed', async () => {
      const getItem = await mountWithItem()
      getItem.mockResolvedValue(makeItem([BASE_TAGS[0], BASE_TAGS[2]]))
      const deleteItemTag = vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue()
      await openDeleteTagDialog()

      dialogButton('Delete').click()

      await vi.waitFor(() => expect(tagChips()).toEqual(['km: 42']))
      expect(deleteItemTag).toHaveBeenCalledTimes(1)
      expect(deleteItemTag).toHaveBeenCalledWith(expect.objectContaining({ id: 6 }), 12)
    })
  })

  describe('copying the link', () => {
    it('copies the address of the item and says so', async () => {
      const writeText = vi.fn().mockResolvedValue()
      vi.spyOn(navigator, 'clipboard', 'get').mockReturnValue({ writeText })
      await mountWithItem()

      await wrapper.find('.mdi-link').trigger('click')

      await vi.waitFor(() => expect(document.body.textContent).toContain('Link copied to clipboard'))
      expect(writeText).toHaveBeenCalledWith(`${window.location.origin}${ROUTE}`)
    })
  })

  describe('deleting the item', () => {
    const openDeleteItemDialog = async () => {
      await wrapper.find('.mdi-delete').trigger('click')
      await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('Are you sure you want to delete this item?'))
    }

    it('asks first, then deletes the item and goes back', async () => {
      await mountWithItem()
      const deleteItem = vi.spyOn(carabassa, 'deleteItem').mockResolvedValue()
      // The test router has no navigation history, so "goes back" is checked on router.back itself.
      const back = vi.spyOn(useRouter(), 'back').mockImplementation(() => {})
      await openDeleteItemDialog()
      expect(deleteItem).not.toHaveBeenCalled()

      dialogButton('Delete').click()

      await vi.waitFor(() => expect(back).toHaveBeenCalledTimes(1))
      expect(deleteItem).toHaveBeenCalledTimes(1)
      expect(deleteItem).toHaveBeenCalledWith(expect.objectContaining({ id: 6, datasetId: DATASET.id }))
    })

    it('is not in the list when going back to it', async () => {
      const others = [{ ...makeItem(), id: 5 }, { ...makeItem(), id: 7 }]
      const getItems = vi.spyOn(carabassa, 'getItems').mockResolvedValue({
        _embedded: { itemRepresentationList: [others[0], makeItem(), others[1]] },
        page: { size: 24, totalElements: 3, totalPages: 1, number: 0 }
      })
      const openList = async () => {
        useDatasetStore().dataset = { ...DATASET }
        useDatasetStore().datasetsLoaded = true
        wrapper = await mountSuspended(DatasetPage, { route: `/dataset/${DATASET.name}`, attachTo: document.body })
      }
      const shownIds = () => wrapper.findAll('.v-col[title]').map(tile => Number(tile.attributes('title').split(' - ')[0]))
      await openList()
      await vi.waitFor(() => expect(shownIds()).toEqual([5, 6, 7]))
      wrapper.unmount()
      await mountWithItem()
      vi.spyOn(carabassa, 'deleteItem').mockResolvedValue()
      const back = vi.spyOn(useRouter(), 'back').mockImplementation(() => {})
      await openDeleteItemDialog()
      dialogButton('Delete').click()
      await vi.waitFor(() => expect(back).toHaveBeenCalledTimes(1))
      wrapper.unmount()

      await openList()

      await vi.waitFor(() => expect(shownIds()).toEqual([5, 7]))
      expect(wrapper.text()).toContain('2 found')
      expect(getItems).toHaveBeenCalledTimes(1)
    })

    it('stays on the page and shows the reason when deleting fails', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      await mountWithItem()
      vi.spyOn(carabassa, 'deleteItem').mockRejectedValue(new Error('Forbidden'))
      const back = vi.spyOn(useRouter(), 'back').mockImplementation(() => {})
      await openDeleteItemDialog()

      dialogButton('Delete').click()

      await vi.waitFor(() => expect(notification()).toContain('Failed to delete item: Forbidden'))
      expect(back).not.toHaveBeenCalled()
      expect(wrapper.find('h2').text()).toBe('marathon.jpg')
    })
  })
})
