import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { useItemActions } from '~/composables/useItemActions'
import { useAuthStore } from '~/stores/auth'

const makeItem = (overrides = {}) => ({
  id: 42,
  datasetId: 7,
  datasetName: 'holidays',
  ...overrides
})

describe('useItemActions', () => {
  let carabassa
  let actions

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    useAuthStore().setSession({ token: 'token', username: 'alice', role: 'USER' })
    actions = useItemActions()
  })

  afterEach(() => {
    useAuthStore().logout()
    vi.restoreAllMocks()
  })

  describe('isFavorite', () => {
    it('follows the favorite field when the item has it', () => {
      expect(actions.isFavorite(makeItem({ favorite: true, tags: [] }))).toBe(true)
      expect(actions.isFavorite(makeItem({
        favorite: false,
        tags: [{ id: 1, name: 'favorite', value: 'alice' }]
      }))).toBe(false)
    })

    it('without the favorite field, looks for a favorite tag with the user name', () => {
      expect(actions.isFavorite(makeItem({
        tags: [{ id: 1, name: 'favorite', value: 'alice' }]
      }))).toBe(true)
      expect(actions.isFavorite(makeItem({ tags: [] }))).toBe(false)
    })

    it('does not count the favorite tag of another user', () => {
      expect(actions.isFavorite(makeItem({
        tags: [{ id: 1, name: 'favorite', value: 'bob' }]
      }))).toBe(false)
    })
  })

  describe('toggleFavorite', () => {
    it('marks an item by adding a favorite tag with the user name', async () => {
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 99, name: 'favorite', value: 'alice' })
      const deleteItemTag = vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue(undefined)
      const item = makeItem({ favorite: false, tags: [{ id: 5, name: 'place', value: 'beach' }] })

      await actions.toggleFavorite(item)

      expect(addItemTag).toHaveBeenCalledWith(item, { name: 'favorite', value: 'alice' })
      expect(deleteItemTag).not.toHaveBeenCalled()
      expect(item.favorite).toBe(true)
      expect(item.tags).toEqual([
        { id: 5, name: 'place', value: 'beach' },
        { id: 99, name: 'favorite', value: 'alice' }
      ])
    })

    it('unmarks an item by deleting its favorite tag by id', async () => {
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 99 })
      const deleteItemTag = vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue(undefined)
      const item = makeItem({
        favorite: true,
        tags: [
          { id: 5, name: 'place', value: 'beach' },
          { id: 8, name: 'favorite', value: 'bob' },
          { id: 9, name: 'favorite', value: 'alice' }
        ]
      })

      await actions.toggleFavorite(item)

      expect(deleteItemTag).toHaveBeenCalledWith(item, 9)
      expect(addItemTag).not.toHaveBeenCalled()
      expect(item.favorite).toBe(false)
      expect(item.tags).toEqual([
        { id: 5, name: 'place', value: 'beach' },
        { id: 8, name: 'favorite', value: 'bob' }
      ])
    })

    it('loads an item that came without its tags before unmarking it', async () => {
      const getItem = vi.spyOn(carabassa, 'getItem').mockResolvedValue(makeItem({
        favorite: true,
        tags: [{ id: 9, name: 'favorite', value: 'alice' }]
      }))
      const deleteItemTag = vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue(undefined)
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 99 })
      const item = makeItem({ favorite: true })

      await actions.toggleFavorite(item)

      expect(getItem).toHaveBeenCalledWith(expect.objectContaining({ id: 42, datasetId: 7 }))
      expect(deleteItemTag).toHaveBeenCalledWith(item, 9)
      expect(addItemTag).not.toHaveBeenCalled()
      expect(item.favorite).toBe(false)
      expect(item.tags).toEqual([])
    })

    it('sends nothing without a user', async () => {
      useAuthStore().logout()
      const getItem = vi.spyOn(carabassa, 'getItem').mockResolvedValue(makeItem())
      const addItemTag = vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 99 })
      const deleteItemTag = vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue(undefined)

      await actions.toggleFavorite(makeItem({ favorite: false, tags: [] }))
      await actions.toggleFavorite(makeItem({ favorite: true }))

      expect(getItem).not.toHaveBeenCalled()
      expect(addItemTag).not.toHaveBeenCalled()
      expect(deleteItemTag).not.toHaveBeenCalled()
    })
  })

  describe('copyLink', () => {
    let success
    let alert

    beforeEach(() => {
      const { $notification } = useNuxtApp()
      success = vi.spyOn($notification, 'success').mockImplementation(() => {})
      alert = vi.spyOn($notification, 'alert').mockImplementation(() => {})
    })

    it('copies the link to the page of the item, with the dataset name encoded', async () => {
      const writeText = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue(undefined)

      await actions.copyLink(makeItem({ datasetName: 'summer 2019' }))

      expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/dataset/summer%202019/item/42`)
      expect(success).toHaveBeenCalledWith('Link copied to clipboard')
      expect(alert).not.toHaveBeenCalled()
    })

    it('says that it could not when the clipboard fails', async () => {
      vi.spyOn(console, 'error').mockImplementation(() => {})
      vi.spyOn(navigator.clipboard, 'writeText').mockRejectedValue(new Error('denied'))

      await actions.copyLink(makeItem())

      expect(alert).toHaveBeenCalledWith('Could not copy the link')
      expect(success).not.toHaveBeenCalled()
    })

    it('says that it could not when there is no clipboard', async () => {
      vi.spyOn(navigator, 'clipboard', 'get').mockReturnValue(undefined)

      await actions.copyLink(makeItem())

      expect(alert).toHaveBeenCalledWith('Could not copy the link')
      expect(success).not.toHaveBeenCalled()
    })
  })
})
