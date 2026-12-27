import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import UserPage from '~/pages/user.vue'
import { useAuthStore } from '~/stores/auth'

const SESSION = { token: 'h.e30.s', username: 'alice', role: 'USER', defaultDataset: 'holidays' }
const DATASETS = [{ id: 1, name: 'holidays' }, { id: 2, name: 'family' }]
const SCRIPT = { id: 1, name: 'backup script', createdAt: '2026-01-05T10:00:00Z', writable: false, expiresAt: null }
const AGENT = { id: 2, name: 'agent', createdAt: '2026-02-01T10:00:00Z', writable: true, expiresAt: '2999-02-01T10:00:00Z' }
const EXPIRED = { id: 3, name: 'old agent', createdAt: '2025-01-05T10:00:00Z', writable: false, expiresAt: '2025-02-04T10:00:00Z' }
const SECRET = 'cbs_kWn7mBq2ZxT4vYp9RsC1dFg6HjL8aQe3UoI5tEw0-_A'

describe('Profile page', () => {
  let wrapper
  let carabassa

  const mountPage = async () => {
    wrapper = await mountSuspended(UserPage, { route: '/user', attachTo: document.body })
    await flushPromises()
    return wrapper
  }

  const pageButton = (text) => wrapper.findAll('.v-btn').find(button => button.text() === text)
  const shownDataset = () => wrapper.findAll('div').findLast(div => div.text().startsWith('Default dataset:'))
    .find('.v-btn').text()

  const activeDialog = () => document.querySelector('.v-dialog.v-overlay--active')
  const dialogButton = (text) => [...(activeDialog()?.querySelectorAll('.v-btn') ?? [])]
    .find(button => button.textContent.trim() === text)
  const field = (label) => [...activeDialog().querySelectorAll('.v-input')]
    .find(input => input.querySelector('label')?.textContent.trim() === label)
  const fieldInput = (label) => field(label).querySelector('input')
  const chosen = (label) => field(label).querySelector('.v-select__selection-text')?.textContent.trim()

  const type = (label, value) => {
    const input = fieldInput(label)
    input.value = value
    input.dispatchEvent(new Event('input'))
  }

  const toasts = () => document.querySelector('#awn-toast-container')?.textContent ?? ''
  const toastIcon = (type) => document.querySelector(`#awn-toast-container .awn-toast-${type} .awn-toast-icon i`)
  const storedSession = () => JSON.parse(localStorage.getItem('carabassa_auth'))

  const openPasswordDialog = async () => {
    await pageButton('Change password').trigger('click')
    await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('Change Password'))
  }

  const typePasswords = async (password, confirmation) => {
    type('New Password', password)
    type('Confirm New Password', confirmation)
    await flushPromises()
  }

  const openDatasetDialog = async () => {
    await pageButton(shownDataset()).trigger('click')
    await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('Default Dataset'))
  }

  const choose = async (label, name) => {
    field(label).querySelector('.v-field').dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    let option
    await vi.waitFor(() => {
      option = [...document.querySelectorAll('.v-overlay--active .v-list-item')]
        .find(item => item.textContent.trim() === name)
      expect(option).toBeDefined()
    })
    option.click()
    await vi.waitFor(() => expect(chosen(label)).toBe(name))
  }

  const chooseDataset = (name) => choose('Dataset shown after login', name)

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    localStorage.clear()
    useAuthStore().setSession({ ...SESSION })
    document.querySelector('#awn-toast-container')?.remove()
    vi.spyOn(carabassa, 'getDatasets').mockResolvedValue(DATASETS)
    vi.spyOn(carabassa, 'getMyTokens').mockResolvedValue([AGENT, SCRIPT])
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    document.querySelector('#awn-toast-container')?.remove()
    vi.restoreAllMocks()
  })

  describe('changing the password', () => {
    it.each([
      ['shorter than 4 characters', 'abc', 'abc'],
      ['different from the confirmation', 'secret', 'secrer']
    ])('cannot be updated with a password %s', async (_case, password, confirmation) => {
      const changeMyPassword = vi.spyOn(carabassa, 'changeMyPassword').mockResolvedValue()
      await mountPage()
      await openPasswordDialog()

      await typePasswords(password, confirmation)

      await vi.waitFor(() => expect(dialogButton('Update').disabled).toBe(true))
      dialogButton('Update').click()
      await flushPromises()
      expect(changeMyPassword).not.toHaveBeenCalled()
    })

    it('cannot be updated after changing only the new password', async () => {
      const changeMyPassword = vi.spyOn(carabassa, 'changeMyPassword').mockResolvedValue()
      await mountPage()
      await openPasswordDialog()
      await typePasswords('secret', 'secret')
      await vi.waitFor(() => expect(dialogButton('Update').disabled).toBe(false))

      type('New Password', 'other-one')

      await vi.waitFor(() => expect(dialogButton('Update').disabled).toBe(true))
      expect(activeDialog().textContent).toContain('Passwords must match')
      dialogButton('Update').click()
      await flushPromises()
      expect(changeMyPassword).not.toHaveBeenCalled()

      type('New Password', 'secret')

      await vi.waitFor(() => expect(dialogButton('Update').disabled).toBe(false))
      expect(activeDialog().textContent).not.toContain('Passwords must match')
    })

    it('does not complain about the confirmation before it is filled in', async () => {
      vi.spyOn(carabassa, 'changeMyPassword').mockResolvedValue()
      await mountPage()
      await openPasswordDialog()

      type('New Password', 'abc')

      await vi.waitFor(() =>
        expect(activeDialog().textContent).toContain('Password must be at least 4 characters'))
      expect(activeDialog().textContent).not.toContain('Confirmation is required')
      expect(activeDialog().textContent).not.toContain('Passwords must match')

      await typePasswords('secret', 'secret')
      await vi.waitFor(() => expect(dialogButton('Update').disabled).toBe(false))
      dialogButton('Update').click()
      await vi.waitFor(() => expect(activeDialog()).toBeNull())

      await openPasswordDialog()
      await flushPromises()
      expect(activeDialog().textContent).not.toContain('Confirmation is required')
      expect(activeDialog().textContent).not.toContain('Passwords must match')
      expect(activeDialog().textContent).not.toContain('Password is required')
    })

    it('sends the new password and closes the dialog when both match', async () => {
      const changeMyPassword = vi.spyOn(carabassa, 'changeMyPassword').mockResolvedValue()
      await mountPage()
      await openPasswordDialog()

      await typePasswords('secret', 'secret')
      await vi.waitFor(() => expect(dialogButton('Update').disabled).toBe(false))
      dialogButton('Update').click()

      await vi.waitFor(() => expect(activeDialog()).toBeNull())
      expect(changeMyPassword).toHaveBeenCalledTimes(1)
      expect(changeMyPassword).toHaveBeenCalledWith('secret')
      await vi.waitFor(() => expect(toastIcon('success')).not.toBeNull())
      expect(toastIcon('success').classList).toContain('mdi')
      expect(toastIcon('success').classList).toContain('mdi-check-circle')
    })

    it('shows the reason when the change fails', async () => {
      vi.spyOn(carabassa, 'changeMyPassword').mockRejectedValue(new Error('Password too weak'))
      await mountPage()
      await openPasswordDialog()

      await typePasswords('secret', 'secret')
      await vi.waitFor(() => expect(dialogButton('Update').disabled).toBe(false))
      dialogButton('Update').click()

      await vi.waitFor(() => expect(toasts()).toContain('Password too weak'))
      expect(toastIcon('alert').classList).toContain('mdi')
      expect(toastIcon('alert').classList).toContain('mdi-alert')
    })
  })

  describe('changing the default dataset', () => {
    it('sends the chosen dataset, shows it and keeps it in the stored session', async () => {
      const changeMyDefaultDataset = vi.spyOn(carabassa, 'changeMyDefaultDataset').mockResolvedValue()
      await mountPage()
      expect(shownDataset()).toBe('holidays')
      await openDatasetDialog()

      await chooseDataset('family')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(shownDataset()).toBe('family'))
      expect(changeMyDefaultDataset).toHaveBeenCalledTimes(1)
      expect(changeMyDefaultDataset).toHaveBeenCalledWith('family')
      expect(storedSession()).toEqual({ ...SESSION, defaultDataset: 'family' })
      await vi.waitFor(() => expect(activeDialog()).toBeNull())
    })

    it('shows "Not set" when the dataset is cleared', async () => {
      const changeMyDefaultDataset = vi.spyOn(carabassa, 'changeMyDefaultDataset').mockResolvedValue()
      await mountPage()
      await openDatasetDialog()

      activeDialog().querySelector('.v-field__clearable .v-icon').click()
      await vi.waitFor(() =>
        expect(activeDialog().querySelector('.v-select__selection-text')).toBeNull())
      dialogButton('Save').click()

      await vi.waitFor(() => expect(shownDataset()).toBe('Not set'))
      expect(changeMyDefaultDataset).toHaveBeenCalledWith(null)
      expect(storedSession()).toEqual({ ...SESSION, defaultDataset: null })
    })

    it('shows the reason and keeps the previous dataset when the change fails', async () => {
      vi.spyOn(carabassa, 'changeMyDefaultDataset').mockRejectedValue(new Error('Dataset not found'))
      await mountPage()
      await openDatasetDialog()

      await chooseDataset('family')
      dialogButton('Save').click()

      await vi.waitFor(() => expect(toasts()).toContain('Dataset not found'))
      expect(shownDataset()).toBe('holidays')
      expect(storedSession()).toEqual(SESSION)
    })
  })

  describe('personal tokens', () => {
    const rows = () => wrapper.findAll('.v-list-item')
    const names = () => rows().map(row => row.find('.v-list-item-title').text())
    const details = () => rows().map(row => row.findAll('.v-list-item-subtitle').map(detail => detail.text()))
    const shownToken = () => activeDialog().querySelector('textarea')?.value
    // a field keeps its value out of the text of the page
    const inThePage = (text) => document.body.innerHTML.includes(text)
      || [...document.querySelectorAll('input, textarea')].some(field => field.value.includes(text))

    const openNewDialog = async () => {
      await pageButton('New token').trigger('click')
      await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('New token'))
    }

    const createToken = async (name, options = {}) => {
      await openNewDialog()
      type('Name', name)
      for (const [label, option] of Object.entries(options)) await choose(label, option)
      await vi.waitFor(() => expect(dialogButton('Create').disabled).toBe(false))
      dialogButton('Create').click()
    }

    const askToRevoke = async (name) => {
      await rows()[names().indexOf(name)].find('.v-btn').trigger('click')
      await vi.waitFor(() => expect(activeDialog()?.textContent).toContain('Revoke token'))
    }

    it('lists the name, the permission and the dates of each one', async () => {
      carabassa.getMyTokens.mockResolvedValue([EXPIRED, AGENT, SCRIPT])
      await mountPage()

      const date = (text) => new Date(text).toLocaleDateString(undefined, { dateStyle: 'medium' })
      expect(names()).toEqual(['old agent', 'agent', 'backup script'])
      expect(details()).toEqual([
        ['Read-only', `Created on ${date(EXPIRED.createdAt)}`, `Expired on ${date(EXPIRED.expiresAt)}`],
        ['Read and write', `Created on ${date(AGENT.createdAt)}`, `Expires on ${date(AGENT.expiresAt)}`],
        ['Read-only', `Created on ${date(SCRIPT.createdAt)}`, 'Never expires']
      ])
      expect(wrapper.text()).not.toContain('You have no tokens.')
    })

    it('says that there are none', async () => {
      carabassa.getMyTokens.mockResolvedValue([])
      await mountPage()

      expect(wrapper.text()).toContain('You have no tokens.')
      expect(rows()).toHaveLength(0)
    })

    it('shows the reason when they cannot be loaded', async () => {
      carabassa.getMyTokens.mockRejectedValue(new Error('Unexpected error'))
      await mountPage()

      await vi.waitFor(() => expect(toasts()).toContain('Error loading tokens: Unexpected error'))
      expect(wrapper.text()).not.toContain('You have no tokens.')
    })

    it('adds a new one to the list, and shows it until the dialog is closed', async () => {
      const createMyToken = vi.spyOn(carabassa, 'createMyToken').mockResolvedValue({ ...AGENT, token: SECRET })
      carabassa.getMyTokens.mockResolvedValueOnce([SCRIPT])
      await mountPage()
      expect(names()).toEqual(['backup script'])

      await createToken(' agent ')

      await vi.waitFor(() => expect(shownToken()).toBe(SECRET))
      expect(createMyToken).toHaveBeenCalledTimes(1)
      expect(createMyToken).toHaveBeenCalledWith({ name: 'agent', writable: false, expiration: 'YEAR_1' })
      expect(activeDialog().textContent).toContain('Copy it now. You will not be able to see it again.')
      await vi.waitFor(() => expect(names()).toEqual(['agent', 'backup script']))

      document.querySelector('.v-overlay--active .v-overlay__scrim').click()
      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
      await flushPromises()
      expect(shownToken()).toBe(SECRET)

      dialogButton('Close').click()
      await vi.waitFor(() => expect(activeDialog()).toBeNull())
      expect(inThePage(SECRET)).toBe(false)

      await openNewDialog()
      expect(fieldInput('Name').value).toBe('')
      expect(shownToken()).toBeUndefined()
      expect(inThePage(SECRET)).toBe(false)
    })

    it.each([
      ['30 days', 'DAYS_30'],
      ['90 days', 'DAYS_90'],
      ['Never', 'NEVER']
    ])('sends the chosen permission and when it expires: %s', async (option, expiration) => {
      const createMyToken = vi.spyOn(carabassa, 'createMyToken').mockResolvedValue({ ...AGENT, token: SECRET })
      await mountPage()

      await createToken('agent', { Permission: 'Read and write', Expires: option })

      await vi.waitFor(() => expect(shownToken()).toBe(SECRET))
      expect(createMyToken).toHaveBeenCalledWith({ name: 'agent', writable: true, expiration })

      dialogButton('Close').click()
      await vi.waitFor(() => expect(activeDialog()).toBeNull())
      await openNewDialog()
      expect(chosen('Permission')).toBe('Read-only')
      expect(chosen('Expires')).toBe('1 year')
    })

    it.each([
      ['without a name', ' ', 'Name is required'],
      ['with a name that is too long', 'a'.repeat(101), 'Name must be at most 100 characters']
    ])('cannot create one %s', async (_case, name, reason) => {
      const createMyToken = vi.spyOn(carabassa, 'createMyToken').mockResolvedValue({ ...AGENT, token: SECRET })
      await mountPage()
      await openNewDialog()

      type('Name', name)

      await vi.waitFor(() => expect(activeDialog().textContent).toContain(reason))
      expect(dialogButton('Create').disabled).toBe(true)
      dialogButton('Create').click()
      await flushPromises()
      expect(createMyToken).not.toHaveBeenCalled()
    })

    it('does not count the spaces around the name', async () => {
      const createMyToken = vi.spyOn(carabassa, 'createMyToken').mockResolvedValue({ ...AGENT, token: SECRET })
      await mountPage()

      await createToken(` ${'a'.repeat(100)} `)

      await vi.waitFor(() =>
        expect(createMyToken).toHaveBeenCalledWith(expect.objectContaining({ name: 'a'.repeat(100) })))
    })

    it('shows the reason and keeps the name when it cannot be created', async () => {
      vi.spyOn(carabassa, 'createMyToken').mockRejectedValue(new Error('You already have a token with this name'))
      await mountPage()

      await createToken('agent')

      await vi.waitFor(() => expect(toasts()).toContain('You already have a token with this name'))
      expect(fieldInput('Name').value).toBe('agent')
      expect(dialogButton('Create').disabled).toBe(false)
    })

    it('copies the new one', async () => {
      vi.spyOn(carabassa, 'createMyToken').mockResolvedValue({ ...AGENT, token: SECRET })
      const writeText = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue(undefined)
      await mountPage()
      await createToken('agent')
      await vi.waitFor(() => expect(shownToken()).toBe(SECRET))

      dialogButton('Copy').click()

      await vi.waitFor(() => expect(toasts()).toContain('Token copied'))
      expect(writeText).toHaveBeenCalledWith(SECRET)
    })

    it.each([
      ['refuses to copy it', () => vi.spyOn(navigator.clipboard, 'writeText').mockRejectedValue(new Error('denied'))],
      ['has no clipboard', () => vi.spyOn(navigator, 'clipboard', 'get').mockReturnValue(undefined)]
    ])('says what to do when the browser %s', async (_case, breakClipboard) => {
      vi.spyOn(carabassa, 'createMyToken').mockResolvedValue({ ...AGENT, token: SECRET })
      breakClipboard()
      await mountPage()
      await createToken('agent')
      await vi.waitFor(() => expect(shownToken()).toBe(SECRET))

      dialogButton('Copy').click()

      await vi.waitFor(() =>
        expect(toasts()).toContain('Could not copy it. Select the text and copy it by hand.'))
      expect(shownToken()).toBe(SECRET)
    })

    it('revokes one only after confirming', async () => {
      const revokeMyToken = vi.spyOn(carabassa, 'revokeMyToken').mockResolvedValue()
      await mountPage()

      await askToRevoke('agent')
      expect(activeDialog().textContent).toContain('The token agent will stop working at once.')
      dialogButton('Cancel').click()
      await vi.waitFor(() => expect(activeDialog()).toBeNull())
      expect(revokeMyToken).not.toHaveBeenCalled()

      await askToRevoke('agent')
      carabassa.getMyTokens.mockResolvedValue([SCRIPT])
      dialogButton('Revoke').click()

      await vi.waitFor(() => expect(names()).toEqual(['backup script']))
      expect(revokeMyToken).toHaveBeenCalledTimes(1)
      expect(revokeMyToken).toHaveBeenCalledWith(AGENT.id)
      expect(activeDialog()).toBeNull()
    })

    it('shows the reason when one cannot be revoked', async () => {
      vi.spyOn(carabassa, 'revokeMyToken').mockRejectedValue(new Error('Token id=2 not found'))
      await mountPage()

      await askToRevoke('agent')
      dialogButton('Revoke').click()

      await vi.waitFor(() => expect(toasts()).toContain('Token id=2 not found'))
      expect(names()).toEqual(['agent', 'backup script'])
    })

    it('has no tokens when the application has no authentication', async () => {
      const settings = useRuntimeConfig().public
      settings.authEnabled = false
      try {
        await mountPage()

        expect(wrapper.text()).toContain('Default dataset:')
        expect(wrapper.text()).not.toContain('Personal tokens')
        expect(carabassa.getMyTokens).not.toHaveBeenCalled()
      } finally {
        settings.authEnabled = true
      }
    })
  })
})
