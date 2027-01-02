import { describe, it, expect, vi, afterEach } from 'vitest'
import { mountSuspended, mockNuxtImport } from '@nuxt/test-utils/runtime'
import ErrorPage from '~/error.vue'

const { clearError } = vi.hoisted(() => ({ clearError: vi.fn() }))
mockNuxtImport('clearError', () => clearError)

describe('Error page', () => {
  let wrapper

  const mountError = async (error) => {
    wrapper = await mountSuspended(ErrorPage, { props: { error }, attachTo: document.body })
  }

  afterEach(() => {
    wrapper.unmount()
    clearError.mockClear()
  })

  it('says that the page does not exist, and goes to the home page', async () => {
    await mountError({ statusCode: 404, message: 'Page not found: /nothing' })
    expect(wrapper.text()).toContain('Page not found')
    expect(wrapper.text()).toContain('This address is not in Carabassa.')

    await wrapper.find('.v-btn').trigger('click')

    expect(clearError).toHaveBeenCalledWith({ redirect: '/' })
  })

  it('shows the message of any other error', async () => {
    await mountError({ statusCode: 500, message: 'The disk is full' })

    expect(wrapper.text()).toContain('Something went wrong')
    expect(wrapper.text()).toContain('The disk is full')
  })
})
