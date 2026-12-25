import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import UserPage from '~/pages/user.vue'
import { useAuthStore } from '~/stores/auth'

const SESSION = { token: 'h.e30.s', username: 'alice', role: 'USER', defaultDataset: 'holidays' }
const DATASETS = [{ id: 1, name: 'holidays' }, { id: 2, name: 'family' }]

describe('Profile page', () => {
  let wrapper
  let carabassa

  const mountPage = async () => {
    wrapper = await mountSuspended(UserPage, { route: '/user', attachTo: document.body })
    await flushPromises()
    return wrapper
  }

  const pageButton = (text) => wrapper.findAll('.v-btn').find(button => button.text() === text)
  const shownDataset = () => wrapper.text().match(/Default dataset:\s*(.+)$/)[1].trim()

  const activeDialog = () => document.querySelector('.v-dialog.v-overlay--active')
  const dialogButton = (text) => [...(activeDialog()?.querySelectorAll('.v-btn') ?? [])]
    .find(button => button.textContent.trim() === text)
  const fieldInput = (label) => [...activeDialog().querySelectorAll('.v-input')]
    .find(input => input.querySelector('label')?.textContent.trim() === label)
    .querySelector('input')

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

  const chooseDataset = async (name) => {
    activeDialog().querySelector('.v-select .v-field').dispatchEvent(new MouseEvent('mousedown', { bubbles: true }))
    let option
    await vi.waitFor(() => {
      option = [...document.querySelectorAll('.v-overlay--active .v-list-item')]
        .find(item => item.textContent.trim() === name)
      expect(option).toBeDefined()
    })
    option.click()
    await vi.waitFor(() =>
      expect(activeDialog().querySelector('.v-select__selection-text')?.textContent.trim()).toBe(name))
  }

  beforeEach(() => {
    carabassa = useNuxtApp().$carabassa
    localStorage.clear()
    useAuthStore().setSession({ ...SESSION })
    document.querySelector('#awn-toast-container')?.remove()
    vi.spyOn(carabassa, 'getDatasets').mockResolvedValue(DATASETS)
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
})
