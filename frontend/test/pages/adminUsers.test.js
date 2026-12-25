import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import UsersPage from '~/pages/admin/users.vue'
import { useAuthStore } from '~/stores/auth'

const ADMIN = { id: 1, username: 'admin', role: 'ADMIN', enabled: true, createdAt: '2024-01-01T10:00:00Z' }
const ALICE = { id: 2, username: 'alice', role: 'USER', enabled: true, createdAt: '2024-02-01T10:00:00Z' }
const BOB = { id: 3, username: 'bob', role: 'TAGGER', enabled: false, createdAt: '2024-03-01T10:00:00Z' }
const CAROL = { id: 4, username: 'carol', role: 'USER', enabled: true, createdAt: '2024-04-01T10:00:00Z' }

describe('User management page', () => {
  let wrapper
  let carabassa

  const mountPage = async () => {
    wrapper = await mountSuspended(UsersPage, { route: '/admin/users', attachTo: document.body })
    return wrapper
  }

  const rows = () => wrapper.findAll('tbody tr')
  const row = (username) => rows().find(tr => tr.findAll('td')[1]?.text() === username)
  const cells = (username) => row(username).findAll('td').map(td => td.text())

  const activeDialog = () => document.querySelector('.v-dialog.v-overlay--active')
  const dialogButton = (text) => [...(activeDialog()?.querySelectorAll('.v-btn') ?? [])]
    .find(button => button.textContent.trim() === text)
  const field = (label) => [...activeDialog().querySelectorAll('.v-input')]
    .find(input => input.querySelector('label')?.textContent.trim() === label)
  const fieldInput = (label) => field(label).querySelector('input')
  const selectedRole = () => field('Role').querySelector('.v-select__selection-text')?.textContent.trim()
  const enabledSwitch = () => field('Enabled').querySelector('input[type="checkbox"]')

  const type = (label, value) => {
    const input = fieldInput(label)
    input.value = value
    input.dispatchEvent(new Event('input'))
  }

  const toasts = () => document.querySelector('#awn-toast-container')?.textContent ?? ''
  const toastIcon = (type) => document.querySelector(`#awn-toast-container .awn-toast-${type} .awn-toast-icon i`)

  const waitForUsers = async (...usernames) => {
    await vi.waitFor(() => expect(rows().map(tr => tr.findAll('td')[1]?.text())).toEqual(usernames))
  }

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    useAuthStore().setSession({ token: 'token', username: 'admin', role: 'ADMIN' })
    document.querySelector('#awn-toast-container')?.remove()
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    document.querySelector('#awn-toast-container')?.remove()
    vi.restoreAllMocks()
  })

  it('lists each user with their role and status, and admin cannot be deleted', async () => {
    vi.spyOn(carabassa, 'getUsers').mockResolvedValue([ADMIN, ALICE, BOB])

    await mountPage()

    await waitForUsers('admin', 'alice', 'bob')
    expect(cells('admin').slice(0, 4)).toEqual(['1', 'admin', 'ADMIN', 'Active'])
    expect(cells('alice').slice(0, 4)).toEqual(['2', 'alice', 'USER', 'Active'])
    expect(cells('bob').slice(0, 4)).toEqual(['3', 'bob', 'TAGGER', 'Disabled'])
    expect(row('admin').find('.mdi-pencil').exists()).toBe(true)
    expect(row('admin').find('.mdi-delete').exists()).toBe(false)
    expect(row('alice').find('.mdi-delete').exists()).toBe(true)
    expect(row('bob').find('.mdi-delete').exists()).toBe(true)
  })

  it('creates a user with the role USER and enabled by default, then reloads the list', async () => {
    const dave = { id: 5, username: 'dave', role: 'USER', enabled: true, createdAt: '2024-05-01T10:00:00Z' }
    const getUsers = vi.spyOn(carabassa, 'getUsers')
      .mockResolvedValueOnce([ADMIN, ALICE])
      .mockResolvedValue([ADMIN, ALICE, dave])
    const createUser = vi.spyOn(carabassa, 'createUser').mockResolvedValue(dave)
    const updateUser = vi.spyOn(carabassa, 'updateUser').mockResolvedValue()
    await mountPage()
    await waitForUsers('admin', 'alice')

    wrapper.findAll('.v-btn').find(button => button.text() === 'Add User').element.click()

    await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('New User'))
    expect(fieldInput('Username').value).toBe('')
    expect(fieldInput('Password').value).toBe('')
    expect(selectedRole()).toBe('USER')
    expect(enabledSwitch().checked).toBe(true)

    type('Username', 'dave')
    type('Password', 'secret')
    await flushPromises()
    dialogButton('Save').click()

    await waitForUsers('admin', 'alice', 'dave')
    expect(createUser).toHaveBeenCalledTimes(1)
    expect(createUser).toHaveBeenCalledWith({ username: 'dave', password: 'secret', role: 'USER', enabled: true })
    expect(updateUser).not.toHaveBeenCalled()
    expect(getUsers).toHaveBeenCalledTimes(2)
    await vi.waitFor(() => expect(activeDialog()).toBeNull())
    await vi.waitFor(() => expect(toasts()).toContain('User created successfully'))
    expect(toastIcon('success').classList).toContain('mdi')
    expect(toastIcon('success').classList).toContain('mdi-check-circle')
  })

  it('edits the chosen user with their data and an empty password, and saves it with their id', async () => {
    vi.spyOn(carabassa, 'getUsers').mockResolvedValue([ADMIN, ALICE, BOB, CAROL])
    const updateUser = vi.spyOn(carabassa, 'updateUser').mockResolvedValue()
    const createUser = vi.spyOn(carabassa, 'createUser').mockResolvedValue()
    await mountPage()
    await waitForUsers('admin', 'alice', 'bob', 'carol')

    await row('bob').find('.mdi-pencil').trigger('click')

    await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('Edit User'))
    expect(fieldInput('Username').value).toBe('bob')
    expect(fieldInput('Password').value).toBe('')
    expect(selectedRole()).toBe('TAGGER')
    expect(enabledSwitch().checked).toBe(false)

    type('Username', 'robert')
    await flushPromises()
    dialogButton('Save').click()

    await vi.waitFor(() => expect(updateUser).toHaveBeenCalledTimes(1))
    expect(updateUser).toHaveBeenCalledWith(3, expect.objectContaining({
      id: 3,
      username: 'robert',
      password: '',
      role: 'TAGGER',
      enabled: false
    }))
    expect(createUser).not.toHaveBeenCalled()
  })

  describe('deleting a user', () => {
    const openDeleteDialog = async () => {
      await mountPage()
      await waitForUsers('admin', 'alice', 'bob', 'carol')

      await row('bob').find('.mdi-delete').trigger('click')

      await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('Are you sure you want to delete this user?'))
    }

    it('deletes nothing when cancelled', async () => {
      const getUsers = vi.spyOn(carabassa, 'getUsers').mockResolvedValue([ADMIN, ALICE, BOB, CAROL])
      const deleteUser = vi.spyOn(carabassa, 'deleteUser').mockResolvedValue()
      await openDeleteDialog()

      dialogButton('Cancel').click()

      await vi.waitFor(() => expect(activeDialog()).toBeNull())
      expect(deleteUser).not.toHaveBeenCalled()
      expect(getUsers).toHaveBeenCalledTimes(1)
      await waitForUsers('admin', 'alice', 'bob', 'carol')
    })

    it('deletes that user by id and reloads the list when confirmed', async () => {
      const getUsers = vi.spyOn(carabassa, 'getUsers')
        .mockResolvedValueOnce([ADMIN, ALICE, BOB, CAROL])
        .mockResolvedValue([ADMIN, ALICE, CAROL])
      const deleteUser = vi.spyOn(carabassa, 'deleteUser').mockResolvedValue()
      await openDeleteDialog()

      dialogButton('OK').click()

      await waitForUsers('admin', 'alice', 'carol')
      expect(deleteUser).toHaveBeenCalledTimes(1)
      expect(deleteUser).toHaveBeenCalledWith(3)
      expect(getUsers).toHaveBeenCalledTimes(2)
    })
  })

  it('keeps the form open and shows the reason when saving fails', async () => {
    vi.spyOn(carabassa, 'getUsers').mockResolvedValue([ADMIN, ALICE])
    vi.spyOn(carabassa, 'createUser').mockRejectedValue(new Error('Username already exists'))
    await mountPage()
    await waitForUsers('admin', 'alice')

    wrapper.findAll('.v-btn').find(button => button.text() === 'Add User').element.click()
    await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('New User'))
    type('Username', 'alice')
    type('Password', 'secret')
    await flushPromises()
    dialogButton('Save').click()

    await vi.waitFor(() => expect(toasts()).toContain('Username already exists'))
    expect(toastIcon('alert').classList).toContain('mdi')
    expect(toastIcon('alert').classList).toContain('mdi-alert')
    expect(activeDialog()?.textContent).toContain('New User')
    expect(fieldInput('Username').value).toBe('alice')
  })
})
