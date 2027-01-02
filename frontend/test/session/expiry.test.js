import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import DefaultLayout from '~/layouts/default.vue'
import { useAuthStore } from '~/stores/auth'
import { useDatasetStore } from '~/stores/dataset'

const tokenExpiringAt = (seconds) => `h.${btoa(JSON.stringify({ exp: seconds }))}.s`

const jsonResponse = (status, body) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' }
  })

const savedSession = () => JSON.parse(localStorage.getItem('carabassa_auth'))

const currentPath = () => useRouter().currentRoute.value.path
const wantedPage = () => useRouter().currentRoute.value.query.redirect

const logIn = async (token, role = 'USER') => {
  localStorage.setItem('carabassa_auth', JSON.stringify({
    token,
    username: 'alice',
    role,
    defaultDataset: null
  }))
  await navigateTo('/user')
  await vi.waitFor(() => expect(currentPath()).toBe('/user'))
}

beforeEach(async () => {
  useAuthStore().logout()
  localStorage.clear()
  await navigateTo('/login')
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('API client', () => {
  let fetchMock

  beforeEach(() => {
    fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
  })

  it('sends the session token with each request', async () => {
    await logIn('h.e30.s')
    fetchMock.mockResolvedValue(jsonResponse(200, { _embedded: { datasetEntityRepresentationList: [] } }))

    await useNuxtApp().$carabassa.getDatasets()

    const [url, init] = fetchMock.mock.calls.at(-1)
    expect(String(url)).toContain('/api/dataset')
    expect(new Headers(init.headers).get('Authorization')).toBe('Bearer h.e30.s')
  })

  it('logs the user out and opens the login page when the server answers 401', async () => {
    await logIn('h.e30.s')
    fetchMock.mockResolvedValue(jsonResponse(401, { message: 'Unauthorized' }))

    await expect(useNuxtApp().$carabassa.getDatasets()).rejects.toThrow()

    expect(localStorage.getItem('carabassa_auth')).toBeNull()
    await vi.waitFor(() => expect(window.location.pathname).toBe('/login'))
  })

  it('remembers the page where the server answered 401, to open it after the login', async () => {
    await logIn('h.e30.s')
    window.history.replaceState(null, '', '/dataset/photos?search=on:2026')
    fetchMock.mockImplementation(async () => jsonResponse(401, { message: 'Unauthorized' }))

    await expect(useNuxtApp().$carabassa.getDatasets()).rejects.toThrow()
    // another request of the same page
    await expect(useNuxtApp().$carabassa.getDatasets()).rejects.toThrow()

    expect(window.location.pathname).toBe('/login')
    expect(new URLSearchParams(window.location.search).get('redirect')).toBe('/dataset/photos?search=on:2026')
  })

  it('asks for all the pages of the datasets', async () => {
    await logIn('h.e30.s')
    const datasets = Array.from({ length: 230 }, (_, i) => ({ id: i + 1, name: `dataset-${i + 1}` }))
    fetchMock.mockImplementation(async (url) => {
      const { searchParams } = new URL(String(url), 'http://localhost')
      const page = Number(searchParams.get('page') ?? 0)
      const size = Number(searchParams.get('size') ?? 20)
      return jsonResponse(200, {
        _embedded: { datasetEntityRepresentationList: datasets.slice(page * size, (page + 1) * size) },
        page: { size, totalElements: 230, totalPages: Math.ceil(230 / size), number: page }
      })
    })

    expect(await useNuxtApp().$carabassa.getDatasets()).toEqual(datasets)
    expect(fetchMock).toHaveBeenCalledTimes(3)
  })

  it('gives the reason of the server as the message of an error, with the rest of the answer', async () => {
    await logIn('h.e30.s')
    useDatasetStore().dataset = { id: 7, name: 'holidays' }
    const carabassa = useNuxtApp().$carabassa
    fetchMock.mockImplementation(async () => jsonResponse(400, { message: 'Password is required' }))

    for (const request of [
      () => carabassa.createUser({}),
      () => carabassa.getItems(0, 24),
      () => carabassa.deleteItem({ id: 1, datasetId: 7 }),
      () => carabassa.deleteItemTag({ id: 1, datasetId: 7 }, 2),
      () => carabassa.itemExists('hash'),
      () => carabassa.addItem(new File(['a'], 'a.jpg'))
    ]) {
      const error = await request().catch(err => err)
      expect(error.message).toBe('Password is required')
      expect(error).toMatchObject({ status: 400, data: { message: 'Password is required' }, response: { status: 400 } })
    }
  })

  it('gives the code of an error that has no reason, as when a proxy answers', async () => {
    await logIn('h.e30.s')
    useDatasetStore().dataset = { id: 7, name: 'holidays' }
    fetchMock.mockImplementation(async () => new Response('<html></html>', { status: 502, statusText: 'Bad Gateway' }))

    await expect(useNuxtApp().$carabassa.deleteItem({ id: 1, datasetId: 7 })).rejects.toThrow(/^Error 502 Bad Gateway$/)
  })

  it('knows that a photo exists or is repeated by the code of the answer', async () => {
    await logIn('h.e30.s')
    useDatasetStore().dataset = { id: 7, name: 'holidays' }
    const carabassa = useNuxtApp().$carabassa
    fetchMock.mockImplementation(async (url, { method }) =>
      jsonResponse(method === 'POST' ? 409 : 404, { message: 'Any reason' }))

    expect(await carabassa.itemExists('hash')).toBe(false)
    await expect(carabassa.addItem(new File(['a'], 'a.jpg'))).rejects.toMatchObject({ message: 'Duplicate', isDuplicate: true })
  })
})

describe('Session expiry warning', () => {
  let wrapper
  let expiresAt

  const dialogText = () => document.querySelector('.v-dialog')?.textContent ?? ''

  const dialogButton = (label) =>
    [...document.querySelectorAll('.v-dialog button')].find((button) => button.textContent.trim() === label)

  const mountLayout = async () => {
    const now = new Date('2026-01-01T10:00:00Z')
    expiresAt = now.getTime() / 1000 + 120
    await logIn(tokenExpiringAt(expiresAt))
    vi.spyOn(useNuxtApp().$carabassa, 'getDatasets').mockResolvedValue([])
    vi.spyOn(useNuxtApp().$carabassa, 'getMyTokens').mockResolvedValue([])
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] })
    vi.setSystemTime(now)
    // mountSuspended waits on a timer of its own, so let due timers run
    // without moving the clock until the layout is mounted.
    let mounted = false
    const mounting = mountSuspended(DefaultLayout, { attachTo: document.body, route: '/user' })
      .finally(() => { mounted = true })
    while (!mounted) {
      await vi.advanceTimersByTimeAsync(0)
    }
    wrapper = await mounting
  }

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
  })

  it('warns one minute before the session expires', async () => {
    await mountLayout()

    await vi.advanceTimersByTimeAsync(59_000)
    expect(dialogText()).not.toContain('Session expiring')

    await vi.advanceTimersByTimeAsync(1_000)
    await vi.waitFor(() => expect(dialogText()).toContain('Session expiring'))
  })

  it('keeps the refreshed session when the user chooses to continue', async () => {
    await mountLayout()
    const refreshedToken = tokenExpiringAt(expiresAt + 3600)
    vi.spyOn(useNuxtApp().$carabassa, 'refreshToken').mockResolvedValue({
      token: refreshedToken,
      username: 'alice',
      role: 'USER',
      defaultDataset: null
    })
    await vi.advanceTimersByTimeAsync(60_000)
    await vi.waitFor(() => expect(dialogButton('Continue')).toBeTruthy())

    dialogButton('Continue').click()
    await flushPromises()

    expect(useNuxtApp().$carabassa.refreshToken).toHaveBeenCalledTimes(1)
    expect(savedSession()).toMatchObject({ token: refreshedToken, username: 'alice' })
    await vi.advanceTimersByTimeAsync(60_000)
    expect(savedSession()).toMatchObject({ token: refreshedToken })
    expect(currentPath()).toBe('/user')
  })

  it('ends the session when the user chooses to log out', async () => {
    await mountLayout()
    await vi.advanceTimersByTimeAsync(60_000)
    await vi.waitFor(() => expect(dialogButton('Logout')).toBeTruthy())

    dialogButton('Logout').click()
    await flushPromises()

    expect(localStorage.getItem('carabassa_auth')).toBeNull()
    await vi.waitFor(() => expect(currentPath()).toBe('/login'))
    expect(wantedPage()).toBeUndefined()
  })

  it('ends the session when the user does nothing until it expires, and remembers the page', async () => {
    await mountLayout()
    await vi.advanceTimersByTimeAsync(60_000)
    await vi.waitFor(() => expect(dialogText()).toContain('Session expiring'))

    await vi.advanceTimersByTimeAsync(60_000)

    expect(localStorage.getItem('carabassa_auth')).toBeNull()
    await vi.waitFor(() => expect(currentPath()).toBe('/login'))
    expect(wantedPage()).toBe('/user')
  })
})
