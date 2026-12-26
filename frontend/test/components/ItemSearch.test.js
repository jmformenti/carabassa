import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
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

  describe('suggestions of values that contain quotes', () => {
    let input

    beforeEach(async () => {
      vi.spyOn(useNuxtApp().$carabassa, 'getItemTagValues').mockResolvedValue(['it"s', 'the "old" town', 'Girona'])
      await mountSearch({}, [{ tagName: 'place', type: 'STRING' }])
      input = wrapper.find('#search-input')
    })

    const findSuggestion = (text) => vi.waitFor(() => {
      const option = [...document.querySelectorAll('.v-list-item')].find(item => item.textContent.trim() === text)
      expect(option).toBeTruthy()
      return option
    })

    it.each([
      ['place:the', 'the "old" town', 'place:"the \\"old\\" town" '],
      ['place:it', 'it"s', 'place:"it\\"s" '],
      ['place:gi', 'Girona', 'place:Girona ']
    ])('completes %s as the server understands it', async (typed, suggestion, expected) => {
      await input.setValue(typed)

      const option = await findSuggestion(suggestion)
      option.click()
      await nextTick()

      expect(input.element.value).toBe(expected)
    })

    it('are found again when the value is edited', async () => {
      await input.setValue('place:"it\\"s"')
      const beforeTheLastLetter = 'place:"it\\"'.length
      input.element.setSelectionRange(beforeTheLastLetter, beforeTheLastLetter)

      await input.trigger('click')

      await findSuggestion('it"s')
    })
  })
})
