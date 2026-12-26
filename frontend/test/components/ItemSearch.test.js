import { describe, it, expect, vi, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { nextTick } from 'vue'
import ItemSearch from '~/components/ItemSearch.vue'

describe('ItemSearch', () => {
  let wrapper

  const mountSearch = async (props = {}, tagInfos = []) => {
    vi.spyOn(useNuxtApp().$carabassa, 'getTagInfos').mockResolvedValue(tagInfos)
    wrapper = await mountSuspended(ItemSearch, { props, attachTo: document.body })
    return wrapper
  }

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    vi.restoreAllMocks()
  })

  it('emits the typed text and searches when Enter is pressed', async () => {
    await mountSearch()
    const input = wrapper.find('#search-input')

    await input.setValue('on:2019-07-07')
    await input.trigger('keyup', { key: 'Enter' })

    expect(wrapper.emitted('update:modelValue')).toContainEqual(['on:2019-07-07'])
    expect(wrapper.emitted('search')).toHaveLength(1)
  })

  it('searches when the send icon is clicked', async () => {
    await mountSearch()

    await wrapper.find('.mdi-send').trigger('click')

    expect(wrapper.emitted('search')).toHaveLength(1)
  })

  it('clears the search before searching again when the clear icon is clicked', async () => {
    const events = []
    await mountSearch({
      modelValue: 'on:2019-07-07',
      'onUpdate:modelValue': (value) => events.push(['update:modelValue', value]),
      onSearch: () => events.push(['search'])
    })

    await wrapper.find('.v-field__clearable .v-icon').trigger('click')
    await nextTick()
    await nextTick()

    expect(events).toEqual([['update:modelValue', null], ['search']])
  })

  it('writes a suggestion that contains quotes as the server understands it', async () => {
    vi.spyOn(useNuxtApp().$carabassa, 'getItemTagValues').mockResolvedValue(['it"s', 'the "old" town', 'Girona'])
    await mountSearch({}, [{ tagName: 'place', type: 'STRING' }])
    const input = wrapper.find('#search-input')
    const pick = async (typed, suggestion) => {
      await input.setValue(typed)
      const option = await vi.waitFor(() => {
        const found = [...document.querySelectorAll('.v-list-item')].find(item => item.textContent.trim() === suggestion)
        expect(found).toBeTruthy()
        return found
      })
      option.click()
      await nextTick()
    }

    await pick('place:the', 'the "old" town')
    expect(input.element.value).toBe('place:"the \\"old\\" town" ')

    await pick('place:it', 'it"s')
    expect(input.element.value).toBe('place:"it\\"s" ')

    await pick('place:gi', 'Girona')
    expect(input.element.value).toBe('place:Girona ')
  })
})
