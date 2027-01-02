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

const PAGE_SIZE = 24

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

  const infoRows = () => wrapper.findAll('.info-list dd').map(row => row.text().trim())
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

  const currentPath = () => useRouter().currentRoute.value.path
  // The router of the tests has no history: this is the page that the user came from
  const comeFrom = (path) => {
    vi.spyOn(useRouter().options.history, 'state', 'get').mockReturnValue({ back: path })
    return vi.spyOn(useRouter(), 'back').mockImplementation(() => {})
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

    it('sends the real name when the alias of a tag that is not in the list is typed', async () => {
      const internal = { tagName: 'meta.camera', alias: 'camera', type: 'STRING', internal: true }
      vi.spyOn(carabassa, 'getTagInfos').mockResolvedValue([...TAG_INFOS, internal])
      await mountWithItem()
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      await openAddTagDialog()

      await typeInto('Name', 'camera')
      await typeInto('Value', 'Nikon')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(addItemTag).toHaveBeenCalledTimes(1))
      expect(addItemTag.mock.calls[0][1]).toEqual({ name: 'meta.camera', value: 'Nikon', type: 'STRING' })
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

    it('sends the type of the tag when it has one, whatever the number is', async () => {
      const pace = { tagName: 'race.pace', alias: null, type: 'DOUBLE', description: '' }
      vi.spyOn(carabassa, 'getPublicTagInfos').mockResolvedValue([...TAG_INFOS, pace])
      await mountWithItem()
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      await openAddTagDialog()

      await choose('Name', 'race.pace')
      await typeInto('Value', '5')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(addItemTag).toHaveBeenCalledTimes(1))
      expect(addItemTag.mock.calls[0][1]).toEqual({ name: 'race.pace', value: 5, type: 'DOUBLE' })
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

    it('sends Yes or No and a day of the calendar', async () => {
      await mountWithItem()
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      await openAddTagDialog()
      await typeInto('Name', 'finisher')
      await choose('Type', 'Boolean')
      activeDialog().querySelector('.v-switch input').click()
      dialogButton('Save').click()
      await vi.waitFor(() => expect(addItemTag).toHaveBeenCalledTimes(1))
      await vi.waitFor(() => expect(activeDialog()).toBeUndefined())

      await openAddTagDialog()
      await typeInto('Name', 'race day')
      await choose('Type', 'Date')
      dialogInput('Value').click()
      const day = await vi.waitFor(() => {
        const button = [...document.querySelectorAll('.v-date-picker-month__day-btn')].find(b => b.textContent.trim() === '15')
        expect(button).toBeTruthy()
        return button
      })
      day.click()
      await vi.waitFor(() => expect(dialogInput('Value').value).toMatch(/^\d{4}-\d{2}-15$/))
      const chosenDay = dialogInput('Value').value
      dialogButton('Save').click()

      await vi.waitFor(() => expect(addItemTag).toHaveBeenCalledTimes(2))
      expect(addItemTag.mock.calls.map(([, tag]) => tag)).toEqual([
        { name: 'finisher', value: true, type: 'BOOLEAN' },
        { name: 'race day', value: chosenDay, type: 'DATE' }
      ])
    })

    it('offers the values that the tag already has, and asks for them again only after adding that tag', async () => {
      const getItemTagValues = vi.spyOn(carabassa, 'getItemTagValues').mockResolvedValue(['Barcelona', 'Roma'])
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      const getItem = await mountWithItem()
      const otherTag = { id: 14, name: 'distance', value: 'far' }
      getItem.mockResolvedValue(makeItem([...BASE_TAGS, otherTag]))
      await openAddTagDialog()
      await typeInto('Name', 'distance')
      await typeInto('Value', 'far')
      dialogButton('Save').click()
      await vi.waitFor(() => expect(tagChips()).toContain('distance: far'))
      expect(getItemTagValues.mock.calls).toEqual([['place']])

      getItem.mockResolvedValue(makeItem([...BASE_TAGS, otherTag, { id: 15, name: 'place', value: 'Roma' }]))
      await openAddTagDialog()
      await choose('Value', 'Roma')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(tagChips()).toContain('place: Roma'))
      expect(addItemTag.mock.calls[1][1]).toEqual({ name: 'place', value: 'Roma', type: 'STRING' })
      expect(getItemTagValues.mock.calls).toEqual([['place'], ['place']])
    })

    it('asks for the values again when they could not be loaded', async () => {
      vi.spyOn(console, 'warn').mockImplementation(() => {})
      const getItemTagValues = vi.spyOn(carabassa, 'getItemTagValues').mockResolvedValue(['Roma'])
      getItemTagValues.mockRejectedValueOnce(new Error('Bad Gateway'))
      await mountWithItem()
      await openAddTagDialog()

      await choose('Name', 'km')
      await choose('Name', 'place')
      await choose('Value', 'Roma')

      expect(getItemTagValues.mock.calls).toEqual([['place'], ['place']])
    })

    it('does not offer the values of the tag that was chosen before', async () => {
      const city = { tagName: 'city', alias: null, type: 'STRING', description: '' }
      vi.spyOn(carabassa, 'getPublicTagInfos').mockResolvedValue([...TAG_INFOS, city])
      let answerPlace
      vi.spyOn(carabassa, 'getItemTagValues').mockImplementation(tagName =>
        tagName === 'place' ? new Promise(resolve => { answerPlace = resolve }) : Promise.resolve(['Reus']))
      await mountWithItem()
      await openAddTagDialog()

      await choose('Name', 'city')
      answerPlace(['Roma'])
      await flushPromises()
      await choose('Value', 'Reus')

      expect(menuOption('Roma')).toBeUndefined()
      expect(dialogInput('Value').value).toBe('Reus')
    })

    it('starts again after Cancel, and keeps what was written when it is closed in another way', async () => {
      await mountWithItem()
      await openAddTagDialog()
      await typeInto('Value', 'Lisboa')
      activeDialog().dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
      await vi.waitFor(() => expect(activeDialog()).toBeUndefined())
      await openAddTagDialog()
      expect(dialogInput('Value').value).toBe('Lisboa')

      dialogButton('Cancel').click()
      await vi.waitFor(() => expect(activeDialog()).toBeUndefined())
      await openAddTagDialog()

      expect(dialogInput('Value').value).toBe('')
      expect(dialogField('Name').querySelector('.v-combobox__selection').textContent.trim()).toBe('place')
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

  describe('drawing a box', () => {
    // The photo has 4000 x 3000 pixels, and takes 400 x 300 of the page, 10 px from its corner.
    const showPhoto = async () => {
      const photo = wrapper.find('img.media-content')
      vi.spyOn(photo.element, 'naturalWidth', 'get').mockReturnValue(4000)
      vi.spyOn(photo.element, 'naturalHeight', 'get').mockReturnValue(3000)
      vi.spyOn(photo.element.parentElement, 'getBoundingClientRect')
        .mockReturnValue({ left: 10, top: 10, width: 400, height: 300 })
      await photo.trigger('load')
      return photo
    }
    const mouse = (x, y) => ({ clientX: x, clientY: y })
    const finger = (x, y) => ({ touches: [mouse(x, y)] })
    const liftedFinger = (x, y) => ({ touches: [], changedTouches: [mouse(x, y)] })
    const boxText = () => activeDialog()?.textContent.replace(/\s+/g, ' ')

    const withMouse = [['mousedown', mouse(110, 60)], ['mousemove', mouse(200, 90)], ['mouseup', mouse(210, 110)]]
    const withFinger = [['touchstart', finger(110, 60)], ['touchmove', finger(200, 90)], ['touchend', liftedFinger(210, 110)]]
    const tagRegionButton = () => wrapper.findAll('.v-btn').find(button => button.text() === 'Tag a region')

    it.each([
      ['the mouse', () => {}, withMouse],
      ['a finger, after saying that it will draw', () => tagRegionButton().trigger('click'), withFinger]
    ])('opens the dialog with the box drawn with %s, in pixels of the photo, and sends it', async (_, prepare, events) => {
      await mountWithItem()
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      const photo = await showPhoto()
      await prepare()

      for (const [name, position] of events) await photo.trigger(name, position)

      await vi.waitFor(() => expect(boxText()).toContain('X: 1000, Y: 500, W: 1000, H: 500'))
      await typeInto('Name', 'dog')
      await typeInto('Value', 'Bruna')
      dialogButton('Save').click()
      await vi.waitFor(() => expect(addItemTag).toHaveBeenCalledTimes(1))
      expect(addItemTag.mock.calls[0][1]).toEqual({
        name: 'dog', value: 'Bruna', type: 'STRING', boundingBox: { minX: 1000, minY: 500, width: 1000, height: 500 }
      })
    })

    it('lets a finger over the photo move the page, before and after drawing a box', async () => {
      await mountWithItem()
      const photo = await showPhoto()
      const movesThePage = () => {
        const touch = new Event('touchstart', { bubbles: true, cancelable: true })
        touch.touches = finger(110, 60).touches
        photo.element.dispatchEvent(touch)
        return !touch.defaultPrevented
      }
      const stroke = async () => { for (const [name, position] of withFinger) await photo.trigger(name, position) }

      await stroke()
      expect(activeDialog()).toBeUndefined()
      expect(movesThePage()).toBe(true)

      await tagRegionButton().trigger('click')
      expect(movesThePage()).toBe(false)
      await stroke()
      await vi.waitFor(() => expect(activeDialog()).toBeTruthy())
      expect(movesThePage()).toBe(true)
    })

    it('draws in any direction and stops at the edge of the photo', async () => {
      await mountWithItem()
      const photo = await showPhoto()

      await photo.trigger('mousedown', mouse(110, 110))
      await photo.trigger('mouseup', mouse(-50, 5))

      await vi.waitFor(() => expect(boxText()).toContain('X: 0, Y: 0, W: 1000, H: 1000'))
    })

    it('ignores a click without drawing', async () => {
      await mountWithItem()
      const photo = await showPhoto()

      await photo.trigger('mousedown', mouse(110, 60))
      await photo.trigger('mouseup', mouse(110, 60))
      await flushPromises()

      expect(activeDialog()).toBeUndefined()
    })

    it('sends no box when it is removed in the dialog', async () => {
      await mountWithItem()
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      const photo = await showPhoto()
      await photo.trigger('mousedown', mouse(110, 60))
      await photo.trigger('mouseup', mouse(210, 110))
      await vi.waitFor(() => expect(boxText()).toContain('X: 1000'))

      activeDialog().querySelector('.mdi-delete').closest('button').click()

      await vi.waitFor(() => expect(boxText()).toContain('The whole photo'))
      await typeInto('Name', 'dog')
      await typeInto('Value', 'Bruna')
      dialogButton('Save').click()
      await vi.waitFor(() => expect(addItemTag).toHaveBeenCalledTimes(1))
      expect(addItemTag.mock.calls[0][1]).toEqual({ name: 'dog', value: 'Bruna', type: 'STRING' })
    })

    it('forgets the box after Cancel', async () => {
      await mountWithItem()
      const photo = await showPhoto()
      await photo.trigger('mousedown', mouse(110, 60))
      await photo.trigger('mouseup', mouse(210, 110))
      await vi.waitFor(() => expect(boxText()).toContain('X: 1000'))

      dialogButton('Cancel').click()
      await vi.waitFor(() => expect(activeDialog()).toBeUndefined())
      await openAddTagDialog()

      expect(boxText()).toContain('The whole photo')
    })

    it('shows the boxes of the tags with their value once the photo is loaded', async () => {
      const boundingBox = { minX: 100, minY: 200, width: 300, height: 400 }
      await mountWithItem(makeItem([{ ...BASE_TAGS[0], boundingBox }, BASE_TAGS[1]]))
      const boxes = () => wrapper.findAll('svg.drawing-layer rect').map(rect => rect.attributes())
      expect(boxes()).toEqual([])

      await showPhoto()

      expect(boxes()).toMatchObject([{ x: '100', y: '200', width: '300', height: '400' }])
      expect(wrapper.find('svg.drawing-layer text').text()).toBe('42')
    })

    it('shows the box of a tag starting with meta. only with Show all', async () => {
      const boundingBox = { minX: 100, minY: 200, width: 300, height: 400 }
      await mountWithItem(makeItem([{ ...BASE_TAGS[2], boundingBox }]))
      await showPhoto()
      expect(wrapper.find('svg.drawing-layer rect').exists()).toBe(false)

      await wrapper.find('.show-all-toggle input').setValue(true)

      expect(wrapper.find('svg.drawing-layer text').text()).toBe('Nikon')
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

    it.each([
      ['arrives', ({ resolve }, item) => resolve(item)],
      ['fails', ({ reject }) => reject(new Error('Failed to fetch'))]
    ])('shows the last tags, although the answer from before the deletion %s later', async (_, end) => {
      const getItem = await mountWithItem()
      const added = { id: 14, name: 'distance', value: 'far' }
      let answer
      getItem.mockResolvedValue(makeItem([BASE_TAGS[0], added]))
      getItem.mockImplementationOnce(() => new Promise((resolve, reject) => { answer = { resolve, reject } }))
      vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue()
      await openAddTagDialog()
      await typeInto('Name', 'distance')
      await typeInto('Value', 'far')
      dialogButton('Save').click()
      await vi.waitFor(() => expect(answer).toBeTruthy())
      await vi.waitFor(() => expect(activeDialog()).toBeUndefined())
      await openDeleteTagDialog()
      dialogButton('Delete').click()
      await vi.waitFor(() => expect(tagChips()).toEqual(['km: 42', 'distance: far']))

      end(answer, makeItem([...BASE_TAGS, added]))

      await flushPromises()
      expect(tagChips()).toEqual(['km: 42', 'distance: far'])
      expect(notification()).toBe('')
    })

    it('asks for the values of that tag again, as it may no longer have them', async () => {
      const getItem = await mountWithItem()
      getItem.mockResolvedValue(makeItem([BASE_TAGS[0], BASE_TAGS[2]]))
      vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue()
      await openDeleteTagDialog()

      dialogButton('Delete').click()

      await vi.waitFor(() => expect(tagChips()).toEqual(['km: 42']))
      expect(carabassa.getItemTagValues.mock.calls).toEqual([['place'], ['place']])
    })
  })

  describe('going back', () => {
    it('goes to the page that the user came from', async () => {
      const back = comeFrom('/favorites')
      await mountWithItem()

      await wrapper.find('.back-btn').trigger('click')

      expect(back).toHaveBeenCalledTimes(1)
      expect(currentPath()).toBe(ROUTE)
    })

    it('goes to the list of the dataset when the item was opened with a link', async () => {
      const back = comeFrom(null)
      await mountWithItem()

      await wrapper.find('.back-btn').trigger('click')

      await vi.waitFor(() => expect(currentPath()).toBe(`/dataset/${DATASET.name}`))
      expect(back).not.toHaveBeenCalled()
    })
  })

  describe('the items before and after it', () => {
    const named = (id) => ({ ...makeItem(), id, filename: `photo-${id}.jpg` })
    const button = (name) => wrapper.find(`.item-header .v-btn[aria-label="${name}"]`)
    const shownName = () => wrapper.find('h2').text()
    const pressKey = (key, options) => window.dispatchEvent(new KeyboardEvent('keydown', { key, ...options }))

    const openFromTheList = async (ids, totalItems = ids.length, listState = {}) => {
      useDatasetStore().setListState({
        datasetName: DATASET.name,
        searchString: 'km:42',
        sort: 'size,asc',
        items: ids.map(named),
        totalItems,
        searched: true,
        ...listState
      })
      vi.spyOn(carabassa, 'getItem').mockImplementation(async ({ id }) => named(Number(id)))
      await mountPage()
      await vi.waitFor(() => expect(shownName()).toBe('photo-6.jpg'))
    }

    it('are opened with the buttons, and going back still goes to the list', async () => {
      await openFromTheList([5, 6, 7])
      const push = vi.spyOn(useRouter(), 'push')
      expect(wrapper.find('.item-header').text()).toContain('2 of 3')

      await button('Next').trigger('click')
      await vi.waitFor(() => expect(shownName()).toBe('photo-7.jpg'))
      expect(currentPath()).toBe(`/dataset/${DATASET.name}/item/7`)
      expect(wrapper.find('.item-header').text()).toContain('3 of 3')
      expect(button('Next').attributes('disabled')).toBeDefined()

      await button('Previous').trigger('click')
      await vi.waitFor(() => expect(shownName()).toBe('photo-6.jpg'))
      await button('Previous').trigger('click')
      await vi.waitFor(() => expect(shownName()).toBe('photo-5.jpg'))
      expect(button('Previous').attributes('disabled')).toBeDefined()
      expect(push).not.toHaveBeenCalled()
    })

    it('leave no stale item on the page when the next one cannot be loaded', async () => {
      await openFromTheList([5, 6, 7])
      vi.spyOn(console, 'error').mockImplementation(() => {})
      carabassa.getItem.mockImplementation(async ({ id }) => {
        if (Number(id) === 7) throw new Error('Not Found')
        return named(Number(id))
      })

      await button('Next').trigger('click')

      await vi.waitFor(() => expect(wrapper.find('.v-alert').text()).toContain('Failed to load item details.'))
      expect(wrapper.text()).not.toContain('photo-6.jpg')
      expect(wrapper.find('.item-header').exists()).toBe(false)
    })

    it('are opened with the arrow keys, but not while writing nor with the ones of the browser', async () => {
      await openFromTheList([5, 6, 7])

      pressKey('ArrowLeft', { altKey: true })
      await openAddTagDialog()
      dialogInput('Value').dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }))
      await flushPromises()
      expect(currentPath()).toBe(ROUTE)
      dialogButton('Cancel').click()
      await vi.waitFor(() => expect(activeDialog()).toBeUndefined())

      pressKey('ArrowRight')
      await vi.waitFor(() => expect(shownName()).toBe('photo-7.jpg'))
      pressKey('ArrowLeft')
      await vi.waitFor(() => expect(shownName()).toBe('photo-6.jpg'))
    })

    it('are loaded, with the search and the order of the list, when it has more', async () => {
      const ids = Array.from({ length: PAGE_SIZE }, (_, index) => index + 101).with(-1, 6)
      const getItems = vi.spyOn(carabassa, 'getItems').mockResolvedValue({
        _embedded: { itemRepresentationList: [named(200)] },
        page: { size: PAGE_SIZE, totalElements: PAGE_SIZE + 1, totalPages: 2, number: 1 }
      })
      await openFromTheList(ids, PAGE_SIZE + 1)

      await button('Next').trigger('click')

      await vi.waitFor(() => expect(shownName()).toBe('photo-200.jpg'))
      expect(getItems.mock.calls).toEqual([[1, PAGE_SIZE, 'km:42', 'size,asc']])
      expect(useDatasetStore().listState.items.map(({ id }) => id)).toEqual([...ids, 200])
    })

    it('stays in the same one, and says so, when the next ones cannot be loaded', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      vi.spyOn(carabassa, 'getItems').mockRejectedValue(new Error('The server is down'))
      const ids = Array.from({ length: PAGE_SIZE }, (_, index) => index + 101).with(-1, 6)
      await openFromTheList(ids, PAGE_SIZE + 1)

      await button('Next').trigger('click')

      await vi.waitFor(() => expect(notification()).toContain('Could not load the next one'))
      expect(shownName()).toBe('photo-6.jpg')
    })

    it('do not bring back the user, who left while they were loading', async () => {
      let answer
      vi.spyOn(carabassa, 'getItems').mockReturnValue(new Promise((resolve) => { answer = resolve }))
      const ids = Array.from({ length: PAGE_SIZE }, (_, index) => index + 101).with(-1, 6)
      await openFromTheList(ids, PAGE_SIZE + 1)
      await button('Next').trigger('click')
      await navigateTo('/user')
      const replace = vi.spyOn(useRouter(), 'replace')

      answer({
        _embedded: { itemRepresentationList: [named(200)] },
        page: { size: PAGE_SIZE, totalElements: PAGE_SIZE + 1, totalPages: 2, number: 1 }
      })

      await flushPromises()
      expect(replace).not.toHaveBeenCalled()
      expect(currentPath()).toBe('/user')
    })

    it.each([
      ['this one', PAGE_SIZE],
      ['one before it', PAGE_SIZE - 1]
    ])('do not skip any favorite after taking the mark off %s', async (_, position) => {
      const ids = Array.from({ length: PAGE_SIZE + 2 }, (_, index) => index + 101).with(position - 1, 6)
      let favorites = ids.map(named)
      vi.spyOn(carabassa, 'getFavorites').mockImplementation(async (page, size) => ({
        _embedded: { itemRepresentationList: favorites.slice(page * size, (page + 1) * size) },
        page: { size, totalElements: favorites.length, totalPages: 2, number: page }
      }))
      vi.spyOn(carabassa, 'deleteItemTag').mockImplementation(async ({ id }) => {
        favorites = favorites.filter(item => item.id !== id)
      })
      await openFromTheList(ids.slice(0, PAGE_SIZE), ids.length, { isFavorites: true })
      vi.spyOn(carabassa, 'getItem').mockImplementation(async ({ id }) =>
        ({ ...named(Number(id)), tags: [{ id: 14, name: 'favorite', value: 'alice' }] }))
      wrapper.unmount()
      await mountPage()
      await vi.waitFor(() => expect(wrapper.find('.v-btn[aria-label="Remove favorite"]').exists()).toBe(true))

      await wrapper.find('.v-btn[aria-label="Remove favorite"]').trigger('click')
      await vi.waitFor(() => expect(favorites).toHaveLength(ids.length - 1))
      for (const id of ids.slice(position)) {
        await button('Next').trigger('click')
        await vi.waitFor(() => expect(shownName()).not.toBe(`photo-${ids[ids.indexOf(id) - 1]}.jpg`))
        expect(shownName()).toBe(`photo-${id}.jpg`)
      }
      expect(button('Next').attributes('disabled')).toBeDefined()
    })

    it('do not take the region that was drawn in this one', async () => {
      await openFromTheList([5, 6, 7])
      const photo = wrapper.find('img.media-content')
      vi.spyOn(photo.element, 'naturalWidth', 'get').mockReturnValue(400)
      vi.spyOn(photo.element, 'naturalHeight', 'get').mockReturnValue(300)
      vi.spyOn(photo.element.parentElement, 'getBoundingClientRect')
        .mockReturnValue({ left: 0, top: 0, width: 400, height: 300 })
      await photo.trigger('load')
      await photo.trigger('mousedown', { clientX: 100, clientY: 50 })
      await photo.trigger('mouseup', { clientX: 200, clientY: 100 })
      await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('X: 100'))
      activeDialog().dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
      await vi.waitFor(() => expect(activeDialog()).toBeUndefined())

      await button('Next').trigger('click')
      await vi.waitFor(() => expect(shownName()).toBe('photo-7.jpg'))
      await openAddTagDialog()

      expect(activeDialog().textContent).toContain('The whole photo')
    })

    it('are not offered when the item was opened with a link', async () => {
      await mountWithItem()

      expect(button('Next').exists()).toBe(false)
      expect(button('Previous').exists()).toBe(false)
      pressKey('ArrowRight')
      await flushPromises()
      expect(currentPath()).toBe(ROUTE)
    })

    it('do not take the mark of favorite that was for this one', async () => {
      let answer
      vi.spyOn(carabassa, 'addItemTag').mockReturnValue(new Promise((resolve) => { answer = resolve }))
      await openFromTheList([5, 6, 7])
      await wrapper.find('.v-btn[aria-label="Add favorite"]').trigger('click')
      await button('Next').trigger('click')
      await vi.waitFor(() => expect(shownName()).toBe('photo-7.jpg'))

      answer({ id: 14 })

      const favorites = () => useDatasetStore().listState.items.filter(({ favorite }) => favorite).map(({ id }) => id)
      await vi.waitFor(() => expect(favorites()).toEqual([6]))
    })

    it('makes the list of favorites load again after changing the mark of one', async () => {
      vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
      await openFromTheList([5, 6, 7])
      useDatasetStore().setListState({ isFavorites: true })

      await wrapper.find('.v-btn[aria-label="Add favorite"]').trigger('click')

      await vi.waitFor(() => expect(useDatasetStore().listState.items).toEqual([]))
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
      const back = comeFrom(`/dataset/${DATASET.name}`)
      await openDeleteItemDialog()
      expect(deleteItem).not.toHaveBeenCalled()

      dialogButton('Delete').click()

      await vi.waitFor(() => expect(back).toHaveBeenCalledTimes(1))
      expect(deleteItem).toHaveBeenCalledTimes(1)
      expect(deleteItem).toHaveBeenCalledWith(expect.objectContaining({ id: 6, datasetId: DATASET.id }))
    })

    it('cannot be cancelled once it has begun', async () => {
      let answer
      vi.spyOn(carabassa, 'deleteItem').mockReturnValue(new Promise((resolve) => { answer = resolve }))
      await mountWithItem()
      const back = comeFrom(`/dataset/${DATASET.name}`)
      await openDeleteItemDialog()
      dialogButton('Delete').click()
      await flushPromises()

      dialogButton('Cancel').click()
      activeDialog().dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
      await flushPromises()
      expect(activeDialog()).toBeDefined()

      answer()
      await vi.waitFor(() => expect(back).toHaveBeenCalledTimes(1))
      await vi.waitFor(() => expect(activeDialog()).toBeUndefined())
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
      const shownIds = () => wrapper.findAll('.item-tile').map(tile => Number(tile.attributes('data-id')))
      await openList()
      await vi.waitFor(() => expect(shownIds()).toEqual([5, 6, 7]))
      wrapper.unmount()
      await mountWithItem()
      vi.spyOn(carabassa, 'deleteItem').mockResolvedValue()
      const back = comeFrom(`/dataset/${DATASET.name}`)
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
      const back = comeFrom(`/dataset/${DATASET.name}`)
      await openDeleteItemDialog()

      dialogButton('Delete').click()

      await vi.waitFor(() => expect(notification()).toContain('Failed to delete item: Forbidden'))
      expect(back).not.toHaveBeenCalled()
      expect(wrapper.find('h2').text()).toBe('marathon.jpg')
    })
  })
})
