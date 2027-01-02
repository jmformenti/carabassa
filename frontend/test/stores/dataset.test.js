import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { useItemActions } from '~/composables/useItemActions'
import { useAuthStore } from '~/stores/auth'
import { useDatasetStore } from '~/stores/dataset'

describe('Dataset store: favorite of a list item', () => {
  let carabassa
  let store

  const listItem = () => ({ id: 14, datasetId: 7, datasetName: 'holidays', favorite: false })

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    useAuthStore().setSession({ token: 'token', username: 'alice', role: 'USER' })
    store = useDatasetStore()
  })

  afterEach(() => {
    useAuthStore().logout()
    vi.restoreAllMocks()
  })

  it('can remove the star in the list after it was starred and unstarred in the list and on the page', async () => {
    const actions = useItemActions()
    vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 14 })
    const deleteItemTag = vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue(undefined)
    const item = listItem()
    store.setListState({ items: [item] })

    await actions.toggleFavorite(item) // star in the list
    store.setListItemFavorite(14, false) // the star is removed on the page
    await actions.toggleFavorite(item) // star in the list again

    expect(deleteItemTag).not.toHaveBeenCalled()
    expect(item.favorite).toBe(true)
  })

  it('removes the star in the list, when it was put on the page, with the tag of the server', async () => {
    const actions = useItemActions()
    vi.spyOn(carabassa, 'addItemTag').mockResolvedValue({ id: 20 })
    const deleteItemTag = vi.spyOn(carabassa, 'deleteItemTag').mockResolvedValue(undefined)
    vi.spyOn(carabassa, 'getItem').mockResolvedValue({
      ...listItem(), favorite: true, tags: [{ id: 21, name: 'favorite', value: 'alice' }]
    })
    const item = { ...listItem(), favorite: true, tags: [{ id: 14, name: 'favorite', value: 'alice' }] }
    store.setListState({ items: [item] })

    await actions.toggleFavorite(item) // unstar in the list
    store.setListItemFavorite(14, true) // starred on the page, with another tag
    await actions.toggleFavorite(item)

    expect(deleteItemTag).toHaveBeenLastCalledWith(item, 21)
    expect(item.favorite).toBe(false)
  })
})
