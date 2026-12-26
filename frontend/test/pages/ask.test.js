import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import AskPage from '~/pages/ask.vue'
import { useAuthStore } from '~/stores/auth'
import { useDatasetStore } from '~/stores/dataset'
import { giveHeightToTheItems, scrollToTheEnd } from '../helpers/scroll'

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

const askAnswer = (items, totalItems = items.length, summary = 'Items tagged maria and barcelona', search = 'tag:maria and tag:barcelona') =>
  ({ summary, search, items, totalItems })

const itemPage = (items, totalElements, totalPages) => ({
  _embedded: { itemRepresentationList: items },
  page: { size: PAGE_SIZE, totalElements, totalPages, number: 0 }
})

describe('Ask page', () => {
  let wrapper
  let carabassa

  const mountAsk = async ({ withDataset = true } = {}) => {
    if (withDataset) {
      const datasetStore = useDatasetStore()
      datasetStore.dataset = { ...DATASET }
      datasetStore.datasetsLoaded = true
    }
    wrapper = await mountSuspended(AskPage, { route: '/ask', attachTo: document.body })
    return wrapper
  }

  const questionField = () => wrapper.find('textarea')
  const askButton = () => wrapper.findAll('.v-btn').find(button => button.text() === 'Ask')
  const typeQuestion = (text) => questionField().setValue(text)
  const pressEnter = () => questionField().trigger('keydown', { key: 'Enter' })
  const errorAlert = () => wrapper.find('.v-alert')

  const tile = (id) => wrapper.find(`.v-col[title^="${id} -"]`)
  const shownIds = () => wrapper.findAll('.v-col[title]').map(tile => Number(tile.attributes('title').split(' - ')[0]))

  const activeOverlay = () => document.querySelector('.v-overlay--active')
  const overlayTitle = () => document.querySelector('.v-overlay--active .overlay-card .v-card-title')?.textContent.trim()
  const pressKey = (key) => window.dispatchEvent(new KeyboardEvent('keydown', { key }))

  const httpError = (status, message) => Object.assign(new Error(`HTTP ${status}`), {
    status,
    data: message ? { message } : undefined
  })

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    useAuthStore().setSession({ token: 'token', username: 'alice', role: 'USER' })
    useDatasetStore().$reset()
    giveHeightToTheItems()
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    vi.restoreAllMocks()
  })

  describe('without a dataset', () => {
    it('asks to select a dataset and shows no question field', async () => {
      await mountAsk({ withDataset: false })

      expect(wrapper.text()).toContain('Select a dataset first.')
      expect(questionField().exists()).toBe(false)
      expect(askButton()).toBeUndefined()
    })
  })

  describe('an empty question', () => {
    it.each([['empty', ''], ['only spaces', '   ']])('is not sent when it is %s', async (_, text) => {
      const askItems = vi.spyOn(carabassa, 'askItems').mockResolvedValue(askAnswer([]))
      await mountAsk()

      await typeQuestion(text)
      expect(askButton().attributes('disabled')).toBeDefined()
      await pressEnter()
      await flushPromises()

      expect(askItems).not.toHaveBeenCalled()
    })
  })

  describe('asking', () => {
    it('sends the trimmed question with Enter and shows the summary, the search, the count and the items', async () => {
      const askItems = vi.spyOn(carabassa, 'askItems').mockResolvedValue(askAnswer(makeItems(1, 3), 3))
      await mountAsk()

      await typeQuestion('  Photos of Maria in Barcelona  ')
      await pressEnter()

      await vi.waitFor(() => expect(wrapper.text()).toContain('3 found'))
      expect(askItems).toHaveBeenCalledTimes(1)
      expect(askItems).toHaveBeenCalledWith('Photos of Maria in Barcelona')
      expect(wrapper.text()).toContain('Items tagged maria and barcelona')
      expect(wrapper.find('code').text()).toBe('tag:maria and tag:barcelona')
      expect(shownIds()).toEqual([1, 2, 3])
    })

    it('sends the trimmed question with the button', async () => {
      const askItems = vi.spyOn(carabassa, 'askItems').mockResolvedValue(askAnswer(makeItems(1, 2), 2))
      await mountAsk()

      await typeQuestion(' beach photos ')
      expect(askButton().attributes('disabled')).toBeUndefined()
      await askButton().trigger('click')

      await vi.waitFor(() => expect(wrapper.text()).toContain('2 found'))
      expect(askItems).toHaveBeenCalledTimes(1)
      expect(askItems).toHaveBeenCalledWith('beach photos')
      expect(shownIds()).toEqual([1, 2])
    })
  })

  describe('errors', () => {
    beforeEach(() => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
    })

    it('explains that the search is not configured when the server answers 503', async () => {
      vi.spyOn(carabassa, 'askItems').mockRejectedValue(httpError(503, 'Service Unavailable'))
      await mountAsk()

      await typeQuestion('beach photos')
      await pressEnter()

      await vi.waitFor(() => expect(errorAlert().exists()).toBe(true))
      expect(errorAlert().text()).toContain('not configured')
      expect(errorAlert().text()).toContain('CARABASSA_LLM_URL')
      expect(errorAlert().text()).toContain('CARABASSA_LLM_MODEL')
    })

    it('shows the message sent by the server for any other error', async () => {
      vi.spyOn(carabassa, 'askItems').mockRejectedValue(httpError(400, 'The question is too long'))
      await mountAsk()

      await typeQuestion('beach photos')
      await pressEnter()

      await vi.waitFor(() => expect(errorAlert().exists()).toBe(true))
      expect(errorAlert().text()).toContain('The question is too long')
    })

    it('shows a generic message when the server sends none', async () => {
      vi.spyOn(carabassa, 'askItems').mockRejectedValue(new Error('Failed to fetch'))
      await mountAsk()

      await typeQuestion('beach photos')
      await pressEnter()

      await vi.waitFor(() => expect(errorAlert().exists()).toBe(true))
      expect(errorAlert().text()).toContain('The natural language search failed.')
    })
  })

  describe('a new question', () => {
    it('replaces the previous results', async () => {
      vi.spyOn(carabassa, 'askItems')
        .mockResolvedValueOnce(askAnswer(makeItems(1, 3), 3, 'First summary', 'tag:first'))
        .mockResolvedValueOnce(askAnswer([makeItem(10)], 1, 'Second summary', 'tag:second'))
      await mountAsk()
      await typeQuestion('first question')
      await pressEnter()
      await vi.waitFor(() => expect(wrapper.text()).toContain('3 found'))

      await typeQuestion('second question')
      await pressEnter()

      await vi.waitFor(() => expect(wrapper.text()).toContain('1 found'))
      expect(wrapper.text()).toContain('Second summary')
      expect(wrapper.text()).not.toContain('First summary')
      expect(wrapper.find('code').text()).toBe('tag:second')
      expect(shownIds()).toEqual([10])
    })

    it('replaces the previous error', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      vi.spyOn(carabassa, 'askItems')
        .mockRejectedValueOnce(httpError(400, 'The question is too long'))
        .mockResolvedValueOnce(askAnswer(makeItems(1, 2), 2))
      await mountAsk()
      await typeQuestion('first question')
      await pressEnter()
      await vi.waitFor(() => expect(errorAlert().exists()).toBe(true))

      await typeQuestion('second question')
      await pressEnter()

      await vi.waitFor(() => expect(wrapper.text()).toContain('2 found'))
      expect(errorAlert().exists()).toBe(false)
      expect(wrapper.text()).not.toContain('The question is too long')
    })

    it('clears the previous results when it fails', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      vi.spyOn(carabassa, 'askItems')
        .mockResolvedValueOnce(askAnswer(makeItems(1, 3), 3, 'First summary', 'tag:first'))
        .mockRejectedValueOnce(httpError(400, 'The question is too long'))
      await mountAsk()
      await typeQuestion('first question')
      await pressEnter()
      await vi.waitFor(() => expect(wrapper.text()).toContain('3 found'))

      await typeQuestion('second question')
      await pressEnter()

      await vi.waitFor(() => expect(errorAlert().exists()).toBe(true))
      expect(wrapper.text()).not.toContain('First summary')
      expect(wrapper.text()).not.toContain('3 found')
      expect(shownIds()).toEqual([])
    })
  })

  describe('infinite scroll', () => {
    it('loads the next pages of the search Ask returned, without repeating items, and stops at the last page', async () => {
      vi.spyOn(carabassa, 'askItems').mockResolvedValue(askAnswer(makeItems(1, 24), 50, 'Summary', 'tag:beach'))
      const getItems = vi.spyOn(carabassa, 'getItems').mockImplementation(async (page) => {
        // The second page repeats item 24, as happens when an item is added while browsing.
        if (page === 1) return itemPage(makeItems(24, 47), 50, 3)
        return itemPage(makeItems(48, 50), 50, 3)
      })
      await mountAsk()
      await typeQuestion('beach photos')
      await pressEnter()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(24))

      scrollToTheEnd()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(47))
      scrollToTheEnd()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(50))
      scrollToTheEnd()
      await flushPromises()

      expect(shownIds()).toEqual(makeItems(1, 50).map(item => item.id))
      expect(getItems.mock.calls).toEqual([
        [1, PAGE_SIZE, 'tag:beach', 'archiveTime,desc'],
        [2, PAGE_SIZE, 'tag:beach', 'archiveTime,desc']
      ])
    })

    it('loads nothing more when Ask returned every item', async () => {
      vi.spyOn(carabassa, 'askItems').mockResolvedValue(askAnswer(makeItems(1, 3), 3))
      const getItems = vi.spyOn(carabassa, 'getItems').mockResolvedValue(itemPage([], 3, 1))
      await mountAsk()
      await typeQuestion('beach photos')
      await pressEnter()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(3))

      scrollToTheEnd()
      await flushPromises()

      expect(getItems).not.toHaveBeenCalled()
      expect(shownIds()).toEqual([1, 2, 3])
    })

    it('says that a page failed and loads it when asked to', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      vi.spyOn(carabassa, 'askItems').mockResolvedValue(askAnswer(makeItems(1, 24), 30, 'Summary', 'tag:beach'))
      const getItems = vi.spyOn(carabassa, 'getItems')
        .mockRejectedValueOnce(new Error('Failed to fetch'))
        .mockResolvedValue(itemPage(makeItems(25, 30), 30, 2))
      await mountAsk()
      await typeQuestion('beach photos')
      await pressEnter()
      await vi.waitFor(() => expect(wrapper.text()).toContain('6 items left'))

      scrollToTheEnd()
      await vi.waitFor(() => expect(wrapper.text()).toContain('Could not load more items.'))
      expect(shownIds()).toHaveLength(24)
      await wrapper.findAll('.v-btn').find(button => button.text() === 'Retry').trigger('click')

      await vi.waitFor(() => expect(shownIds()).toHaveLength(30))
      expect(wrapper.text()).not.toContain('Could not load more items.')
      expect(getItems.mock.calls.map(([page]) => page)).toEqual([1, 1])
    })

    it('forgets the failed page with a new question', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      vi.spyOn(carabassa, 'askItems')
        .mockResolvedValueOnce(askAnswer(makeItems(1, 24), 30, 'Summary', 'tag:beach'))
        .mockResolvedValueOnce(askAnswer([makeItem(40)], 1, 'Other summary', 'tag:snow'))
      vi.spyOn(carabassa, 'getItems').mockRejectedValue(new Error('Failed to fetch'))
      await mountAsk()
      await typeQuestion('beach photos')
      await pressEnter()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(24))
      scrollToTheEnd()
      await vi.waitFor(() => expect(wrapper.text()).toContain('Could not load more items.'))

      await typeQuestion('snow photos')
      await pressEnter()

      await vi.waitFor(() => expect(shownIds()).toEqual([40]))
      expect(wrapper.text()).not.toContain('Could not load more items.')
    })
  })

  describe('item overlay', () => {
    const askAndWait = async () => {
      vi.spyOn(carabassa, 'askItems').mockResolvedValue(askAnswer(makeItems(1, 3), 3))
      await mountAsk()
      await typeQuestion('beach photos')
      await pressEnter()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(3))
    }

    it('opens the clicked item', async () => {
      await askAndWait()

      await tile(2).find('.v-img').trigger('click')

      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-2.jpg'))
    })

    it('changes the item with the arrow keys and closes with Escape', async () => {
      await askAndWait()
      await tile(1).find('.v-img').trigger('click')
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-1.jpg'))

      pressKey('ArrowRight')
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-2.jpg'))
      pressKey('ArrowLeft')
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-1.jpg'))
      pressKey('Escape')

      await vi.waitFor(() => expect(activeOverlay()).toBeNull())
    })

    it('loads the next page when going past the last item', async () => {
      vi.spyOn(carabassa, 'askItems').mockResolvedValue(askAnswer(makeItems(1, 24), 25, 'Summary', 'tag:beach'))
      vi.spyOn(carabassa, 'getItems').mockResolvedValue(itemPage([makeItem(25)], 25, 2))
      await mountAsk()
      await typeQuestion('beach photos')
      await pressEnter()
      await vi.waitFor(() => expect(shownIds()).toHaveLength(24))
      await tile(24).find('.v-img').trigger('click')
      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-24.jpg'))

      pressKey('ArrowRight')

      await vi.waitFor(() => expect(overlayTitle()).toBe('photo-25.jpg'))
    })
  })
})
