import { describe, it, expect, vi, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { nextTick } from 'vue'
import ItemSearch from '~/components/ItemSearch.vue'

describe('ItemSearch', () => {
  let wrapper

  const mountSearch = async (props = {}) => {
    vi.spyOn(useNuxtApp().$carabassa, 'getTagInfos').mockResolvedValue([])
    wrapper = await mountSuspended(ItemSearch, { props })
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
})
