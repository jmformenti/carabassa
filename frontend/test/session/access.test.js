import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { useAuthStore } from '~/stores/auth'

const tokenExpiringAt = (seconds) => `h.${btoa(JSON.stringify({ exp: seconds }))}.s`

const saveSession = (session) => {
  localStorage.setItem('carabassa_auth', JSON.stringify(session))
}

const currentPath = () => useRouter().currentRoute.value.path

describe('Page access', () => {
  beforeEach(async () => {
    useAuthStore().logout()
    localStorage.clear()
    await navigateTo('/login')
    const carabassa = useNuxtApp().$carabassa
    vi.spyOn(carabassa, 'getDatasets').mockResolvedValue([])
    vi.spyOn(carabassa, 'getUsers').mockResolvedValue([])
    vi.spyOn(carabassa, 'getMyTokens').mockResolvedValue([])
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it.each(['/', '/ask', '/favorites', '/user', '/admin/users', '/dataset/photos'])(
    'sends a visitor without a session from %s to the login page',
    async (path) => {
      await navigateTo(path)

      await vi.waitFor(() => expect(currentPath()).toBe('/login'))
    }
  )

  it('remembers the page that the visitor wanted, to open it after the login', async () => {
    await navigateTo('/dataset/photos/item/4?from=link')

    await vi.waitFor(() => expect(currentPath()).toBe('/login'))
    expect(useRouter().currentRoute.value.query).toEqual({ redirect: '/dataset/photos/item/4?from=link' })
  })

  it('opens the page when the session is only saved in the browser', async () => {
    saveSession({
      token: tokenExpiringAt(Math.floor(Date.now() / 1000) + 3600),
      username: 'alice',
      role: 'USER',
      defaultDataset: null
    })

    await navigateTo('/user')

    await vi.waitFor(() => expect(currentPath()).toBe('/user'))
  })

  it('sends the visitor to the login page when the saved session is not valid', async () => {
    localStorage.setItem('carabassa_auth', '{not json')

    await navigateTo('/user')

    await vi.waitFor(() => expect(currentPath()).toBe('/login'))
  })

  it('does not let a USER open the user administration', async () => {
    saveSession({
      token: tokenExpiringAt(Math.floor(Date.now() / 1000) + 3600),
      username: 'alice',
      role: 'USER'
    })

    await navigateTo('/admin/users')

    await vi.waitFor(() => expect(currentPath()).toBe('/'))
  })

  it('lets an ADMIN open the user administration', async () => {
    saveSession({
      token: tokenExpiringAt(Math.floor(Date.now() / 1000) + 3600),
      username: 'root',
      role: 'ADMIN'
    })

    await navigateTo('/admin/users')

    await vi.waitFor(() => expect(currentPath()).toBe('/admin/users'))
  })
})
