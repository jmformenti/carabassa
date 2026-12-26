import { describe, it, expect, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import ConfirmDialog from '~/components/ConfirmDialog.vue'

describe('ConfirmDialog', () => {
  let wrapper

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    document.body.innerHTML = ''
  })

  const buttons = () => [...document.body.querySelectorAll('.v-card-actions .v-btn')]

  it('shows raised buttons by default', async () => {
    wrapper = await mountSuspended(ConfirmDialog, {
      props: { modelValue: true, title: 'Delete item' },
      attachTo: document.body
    })

    expect(buttons()).toHaveLength(2)
    buttons().forEach(b => expect(b.classList.contains('v-btn--variant-elevated')).toBe(true))
  })

  it('shows flat text buttons when the variant is text', async () => {
    wrapper = await mountSuspended(ConfirmDialog, {
      props: { modelValue: true, title: 'Delete Tag', variant: 'text' },
      attachTo: document.body
    })

    expect(buttons()).toHaveLength(2)
    buttons().forEach(b => expect(b.classList.contains('v-btn--variant-text')).toBe(true))
  })
})
