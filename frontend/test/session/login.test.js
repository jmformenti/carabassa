import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import LoginPage from '~/pages/login.vue'
import { useAuthStore } from '~/stores/auth'

const jsonResponse = (status, body) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' }
  })

describe('Login page', () => {
  let wrapper
  let fetchMock

  const mountLogin = async (route = '/login') => {
    wrapper = await mountSuspended(LoginPage, { route, attachTo: document.body })
    return wrapper
  }

  const fillAndSubmit = async (username, password) => {
    await wrapper.find('input[name="username"]').setValue(username)
    await wrapper.find('input[name="password"]').setValue(password)
    await wrapper.find('button').trigger('click')
    await flushPromises()
  }

  const loginCalls = () =>
    fetchMock.mock.calls.filter(([url]) => String(url).includes('/api/auth/login'))

  beforeEach(async () => {
    useAuthStore().logout()
    localStorage.clear()
    fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    await navigateTo('/login')
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it.each([
    ['password', 'alice', ''],
    ['username', '', 'secret']
  ])('asks for both fields and sends nothing when the %s is missing', async (_field, username, password) => {
    await mountLogin()

    await fillAndSubmit(username, password)

    expect(wrapper.text()).toContain('Please enter both username and password.')
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('logs in with one request, keeps the session and opens the default dataset', async () => {
    fetchMock.mockResolvedValue(jsonResponse(200, {
      token: 'h.e30.s',
      username: 'alice',
      role: 'USER',
      defaultDataset: 'photos'
    }))
    await mountLogin()

    await fillAndSubmit('alice', 'secret')

    const calls = loginCalls()
    expect(calls).toHaveLength(1)
    const [, init] = calls[0]
    expect(init.method).toBe('POST')
    expect(JSON.parse(init.body)).toEqual({ username: 'alice', password: 'secret' })
    expect(JSON.parse(localStorage.getItem('carabassa_auth'))).toEqual({
      token: 'h.e30.s',
      username: 'alice',
      role: 'USER',
      defaultDataset: 'photos'
    })
    await vi.waitFor(() => expect(useRouter().currentRoute.value.path).toBe('/dataset/photos'))
  })

  it('logs in when Enter is pressed in the password field', async () => {
    fetchMock.mockResolvedValue(jsonResponse(200, {
      token: 'h.e30.s', username: 'alice', role: 'USER', defaultDataset: 'photos'
    }))
    await mountLogin()
    await wrapper.find('input[name="username"]').setValue('alice')
    await wrapper.find('input[name="password"]').setValue('secret')

    // Enter submits the form through its submit button: the button has to be inside it
    expect(wrapper.find('form button[type="submit"]').exists()).toBe(true)
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(loginCalls()).toHaveLength(1)
    await vi.waitFor(() => expect(useRouter().currentRoute.value.path).toBe('/dataset/photos'))
  })

  it('opens the home page after logging in when there is no default dataset', async () => {
    fetchMock.mockResolvedValue(jsonResponse(200, {
      token: 'h.e30.s',
      username: 'bob',
      role: 'USER',
      defaultDataset: null
    }))
    await mountLogin()

    await fillAndSubmit('bob', 'secret')

    expect(loginCalls()).toHaveLength(1)
    expect(JSON.parse(localStorage.getItem('carabassa_auth'))).toMatchObject({ token: 'h.e30.s' })
    await vi.waitFor(() => expect(useRouter().currentRoute.value.path).toBe('/'))
  })

  describe('from a page that needs the session', () => {
    const currentPage = () => useRouter().currentRoute.value.fullPath

    beforeEach(() => {
      fetchMock.mockImplementation(async () => jsonResponse(200, {
        token: 'h.e30.s',
        username: 'alice',
        role: 'USER',
        defaultDataset: 'photos'
      }))
    })

    it('opens that page after logging in', async () => {
      await mountLogin(`/login?redirect=${encodeURIComponent('/dataset/family?search=on:2026')}`)

      await fillAndSubmit('alice', 'secret')

      await vi.waitFor(() => expect(currentPage()).toBe('/dataset/family?search=on:2026'))
    })

    it('does not leave the login page in the history', async () => {
      const push = vi.spyOn(useRouter(), 'push')
      const replace = vi.spyOn(useRouter(), 'replace')
      await mountLogin(`/login?redirect=${encodeURIComponent('/dataset/family/item/4')}`)

      await fillAndSubmit('alice', 'secret')

      await vi.waitFor(() => expect(currentPage()).toBe('/dataset/family/item/4'))
      expect(replace).toHaveBeenCalledWith('/dataset/family/item/4')
      expect(push).not.toHaveBeenCalled()
    })

    it.each(['//example.org', '/\\example.org', 'https://example.org', 'user'])(
      'ignores the address %s, which is not one of this application',
      async (address) => {
        const replace = vi.spyOn(useRouter(), 'replace')
        await mountLogin(`/login?redirect=${encodeURIComponent(address)}`)

        await fillAndSubmit('alice', 'secret')

        await vi.waitFor(() => expect(currentPage()).toBe('/dataset/photos'))
        expect(replace.mock.calls.map(([to]) => to)).not.toContain(address)
        expect(replace).toHaveBeenLastCalledWith('/dataset/photos')
      }
    )
  })

  it('shows an error and stays logged out when the credentials are rejected', async () => {
    fetchMock.mockResolvedValue(jsonResponse(401, { message: 'Bad credentials' }))
    await mountLogin()

    await fillAndSubmit('alice', 'wrong')

    expect(loginCalls()).toHaveLength(1)
    await vi.waitFor(() => expect(wrapper.text()).toContain('Invalid username or password.'))
    expect(localStorage.getItem('carabassa_auth')).toBeNull()
    expect(useRouter().currentRoute.value.path).toBe('/login')
  })
})
