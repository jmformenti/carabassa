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

  it('searches when the magnifier is clicked', async () => {
    await mountSearch()

    await wrapper.find('.mdi-magnify').trigger('click')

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

  describe('filters', () => {
    const TAG_INFOS = [
      { tagName: 'place', type: 'STRING', description: 'Where it was taken', showInHelp: true },
      { tagName: 'race', alias: 'race name', type: 'STRING', description: 'The race', showInHelp: true },
      { tagName: 'meta.camera', type: 'STRING', description: 'The camera', showInHelp: false }
    ]
    const options = () => [...document.querySelectorAll('.v-overlay--active .v-list-item')]
    const names = () => options().map(option => option.querySelector('.v-list-item-title')?.textContent.trim())
    const input = () => wrapper.find('#search-input').element

    const choose = async (name) => {
      await wrapper.find('.v-btn[aria-label="Filters"]').trigger('click')
      await vi.waitFor(() => expect(names()).toContain(name))
      options()[names().indexOf(name)].click()
      await nextTick()
      await nextTick()
    }

    beforeEach(() => {
      vi.spyOn(useNuxtApp().$carabassa, 'getItemTagValues').mockResolvedValue(['Girona', 'Reus'])
    })

    it('has the ones of the dates, the types and the tags to show', async () => {
      await mountSearch({}, TAG_INFOS)

      await wrapper.find('.v-btn[aria-label="Filters"]').trigger('click')

      await vi.waitFor(() => expect(names()).toEqual([
        'A day, a month or a year', 'From a date', 'Until a date', 'Only photos', 'Only videos', 'Where it was taken', 'The race'
      ]))
    })

    it('writes the one of a tag after the text, and waits for its value, which it offers', async () => {
      await mountSearch({ modelValue: 'on:2026' }, TAG_INFOS)

      await choose('Where it was taken')

      expect(input().value).toBe('on:2026 place:')
      expect(document.activeElement).toBe(input())
      expect(wrapper.emitted('search')).toBeUndefined()
      await vi.waitFor(() => expect(names()).toEqual(['Girona', 'Reus']))
      // the menu that closes must not close this one, which Vuetify does a moment later
      await new Promise(resolve => setTimeout(resolve, 100))
      expect(names()).toEqual(['Girona', 'Reus'])
    })

    it('quotes the name of a tag that has spaces', async () => {
      await mountSearch({}, TAG_INFOS)

      await choose('The race')

      expect(input().value).toBe('"race name":')
    })

    it('searches at once by the type, which takes the place of the other one', async () => {
      await mountSearch({ modelValue: 'type:I place:Reus' }, TAG_INFOS)

      await choose('Only videos')

      expect(input().value).toBe('place:Reus type:V')
      expect(wrapper.emitted('search')).toHaveLength(1)
    })

    it('leaves the text in quotes as it is, although it looks like a type', async () => {
      await mountSearch({ modelValue: String.raw`place:"the \"old type:V\" one" type:I` }, TAG_INFOS)

      await choose('Only videos')

      expect(input().value).toBe(String.raw`place:"the \"old type:V\" one" type:V`)
    })
  })

  describe('order', () => {
    it('searches again with the order that is chosen', async () => {
      await mountSearch({ sortField: 'archiveTime' }, [{ tagName: 'race.km', alias: 'km', sortable: true }])

      await wrapper.find('.v-btn[aria-label="Order by Date"]').trigger('click')
      const option = await vi.waitFor(() => {
        const found = [...document.querySelectorAll('.v-overlay--active .v-list-item')].find(item => item.textContent.trim() === 'km')
        expect(found).toBeTruthy()
        return found
      })
      option.click()

      await vi.waitFor(() => expect(wrapper.emitted('search')).toHaveLength(1))
      expect(wrapper.emitted('update:sortField')).toEqual([['race.km']])
    })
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
