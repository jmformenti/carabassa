import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import ImportDialog from '~/components/ImportDialog.vue'
import { useDatasetStore } from '~/stores/dataset'

// IndexedDB cannot store a folder object, because its values() is a function,
// so only the saved folder is replaced; the rest of the queue stays real.
const savedFolder = vi.hoisted(() => ({ current: null }))
mockNuxtImport('useUploadQueue', (original) => () => ({
  ...original(),
  getSavedDirectory: async () => savedFolder.current
}))

const DATASET = { id: 7, name: 'holidays' }

const image = (name, content = name) => new File([content], name, { type: 'image/jpeg', lastModified: 1000 })
const video = (name) => new File([name], name, { type: 'video/mp4', lastModified: 1000 })
const text = (name) => new File([name], name, { type: 'text/plain', lastModified: 1000 })

const folderWith = (name, files) => ({
  name,
  async * values() {
    for (const file of files) {
      yield { kind: 'file', name: file.name, getFile: async () => file }
    }
  }
})

describe('ImportDialog', () => {
  let wrapper
  let carabassa

  const mountDialog = async () => {
    wrapper = await mountSuspended(ImportDialog, {
      props: { modelValue: true },
      attachTo: document.body
    })
    await flushPromises()
    return wrapper
  }

  const activeDialogs = () => [...document.querySelectorAll('.v-dialog.v-overlay--active')]
  const dialogWith = (content) => activeDialogs().find(dialog => dialog.textContent.includes(content))
  const uploadDialog = () => dialogWith('Upload Items')
  const confirmDialog = () => dialogWith('Confirm upload')
  const buttonIn = (dialog, label) => [...(dialog?.querySelectorAll('.v-btn') ?? [])]
    .find(button => button.textContent.trim() === label)

  const click = async (dialog, label) => {
    const button = buttonIn(dialog, label)
    expect(button, `button "${label}"`).toBeTruthy()
    button.click()
    await flushPromises()
  }

  const chooseFiles = async (files) => {
    const input = document.querySelector('input[type=file][multiple]')
    Object.defineProperty(input, 'files', { value: files, configurable: true })
    input.dispatchEvent(new Event('change'))
    await flushPromises()
  }

  const uploadAndConfirm = async () => {
    await click(uploadDialog(), 'Upload')
    await vi.waitFor(() => expect(confirmDialog()).toBeTruthy())
    await click(confirmDialog(), 'Confirm')
    await vi.waitFor(() => expect(buttonIn(uploadDialog(), 'Close')).toBeTruthy())
  }

  const resultFor = (filename) => [...uploadDialog().querySelectorAll('.v-list-item')]
    .find(item => item.querySelector('.font-weight-medium')?.textContent.trim() === filename)

  const chips = () => [...uploadDialog().querySelectorAll('.v-chip')].map(chip => chip.textContent.trim())

  const uploadedNames = (addItem) => addItem.mock.calls.map(([file]) => file.name)

  const pendingNames = async () => (await useUploadQueue().getPendingFromDB()).map(p => p.fileName).sort()

  const goOffline = () => vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)

  beforeEach(async () => {
    carabassa = useNuxtApp().$carabassa
    const datasetStore = useDatasetStore()
    datasetStore.$reset()
    datasetStore.dataset = { ...DATASET }
    savedFolder.current = null
    await useUploadQueue().clearQueue()
  })

  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    delete window.showDirectoryPicker
    vi.restoreAllMocks()
  })

  it('counts only the images and videos among the chosen files', async () => {
    await mountDialog()

    await chooseFiles([image('a.jpg'), text('notes.txt'), video('b.mp4'), image('c.jpg')])

    expect(uploadDialog().textContent).toContain('3 files selected')
  })

  it('asks before uploading, naming the number of files and the dataset, and uploads nothing on cancel', async () => {
    const itemExists = vi.spyOn(carabassa, 'itemExists').mockResolvedValue(false)
    const addItem = vi.spyOn(carabassa, 'addItem').mockResolvedValue({})
    await mountDialog()
    await chooseFiles([image('a.jpg'), image('b.jpg')])

    await click(uploadDialog(), 'Upload')

    await vi.waitFor(() => expect(confirmDialog()).toBeTruthy())
    const question = confirmDialog().querySelector('.v-card-text').textContent.replace(/\s+/g, ' ').trim()
    expect(question).toBe('Upload 2 item(s) to holidays ?')

    await click(confirmDialog(), 'Cancel')

    await vi.waitFor(() => expect(confirmDialog()).toBeFalsy())
    expect(itemExists).not.toHaveBeenCalled()
    expect(addItem).not.toHaveBeenCalled()
    expect(uploadDialog().textContent).toContain('2 files selected')
  })

  it('does not send files that already exist, and counts them and server-rejected duplicates as duplicates', async () => {
    // MD5 of "abc", a well-known test vector.
    const existingHash = '900150983cd24fb0d6963f7d28e17f72'
    const itemExists = vi.spyOn(carabassa, 'itemExists').mockImplementation(async hash => hash === existingHash)
    const addItem = vi.spyOn(carabassa, 'addItem').mockImplementation(async (file) => {
      if (file.name === 'b.jpg') {
        const duplicate = new Error('Duplicate')
        duplicate.isDuplicate = true
        throw duplicate
      }
      return {}
    })
    await mountDialog()
    await chooseFiles([image('a.jpg', 'abc'), image('b.jpg'), image('c.jpg')])

    await uploadAndConfirm()

    expect(itemExists).toHaveBeenCalledWith(existingHash)
    expect(uploadedNames(addItem)).toEqual(['b.jpg', 'c.jpg'])
    expect(chips()).toEqual(['1 uploaded', '2 duplicates'])
  })

  it('shows the error of a failed file and keeps uploading the others', async () => {
    vi.spyOn(carabassa, 'itemExists').mockResolvedValue(false)
    const addItem = vi.spyOn(carabassa, 'addItem').mockImplementation(async (file) => {
      if (file.name === 'a.jpg') throw new Error('Unsupported format')
      return {}
    })
    await mountDialog()
    await chooseFiles([image('a.jpg'), image('b.jpg'), image('c.jpg')])

    await uploadAndConfirm()

    expect(resultFor('a.jpg').textContent).toContain('Unsupported format')
    expect(uploadedNames(addItem)).toEqual(['a.jpg', 'b.jpg', 'c.jpg'])
    expect(chips()).toEqual(['2 uploaded', '1 errors'])
  })

  it('shows the error of a file that cannot be read and keeps uploading the others', async () => {
    vi.spyOn(carabassa, 'itemExists').mockResolvedValue(false)
    const addItem = vi.spyOn(carabassa, 'addItem').mockResolvedValue({})
    const unreadable = image('b.jpg')
    unreadable.arrayBuffer = () => Promise.reject(new DOMException('The file could not be read', 'NotReadableError'))
    await mountDialog()
    await chooseFiles([image('a.jpg'), unreadable, image('c.jpg')])

    await uploadAndConfirm()

    expect(resultFor('b.jpg').textContent).toContain('The file could not be read')
    expect(uploadedNames(addItem)).toEqual(['a.jpg', 'c.jpg'])
    expect(chips()).toEqual(['2 uploaded', '1 errors'])
    expect(await pendingNames()).toEqual([])
  })

  it('summarises the upload, emits imported once and leaves the queue empty', async () => {
    vi.spyOn(carabassa, 'itemExists').mockImplementation(async hash => hash === '900150983cd24fb0d6963f7d28e17f72')
    vi.spyOn(carabassa, 'addItem').mockImplementation(async (file) => {
      if (file.name === 'd.jpg') throw new Error('Server error')
      return {}
    })
    await mountDialog()
    await chooseFiles([image('a.jpg', 'abc'), image('b.jpg'), image('c.jpg'), image('d.jpg')])

    await uploadAndConfirm()

    expect(chips()).toEqual(['2 uploaded', '1 duplicates', '1 errors'])
    expect(wrapper.emitted('imported')).toHaveLength(1)
    expect(await pendingNames()).toEqual([])
  })

  it('does not emit imported when nothing was uploaded', async () => {
    vi.spyOn(carabassa, 'itemExists').mockResolvedValue(true)
    const addItem = vi.spyOn(carabassa, 'addItem').mockResolvedValue({})
    await mountDialog()
    await chooseFiles([image('a.jpg'), image('b.jpg')])

    await uploadAndConfirm()

    expect(addItem).not.toHaveBeenCalled()
    expect(chips()).toEqual(['0 uploaded', '2 duplicates'])
    expect(wrapper.emitted('imported')).toBeUndefined()
    expect(await pendingNames()).toEqual([])
  })

  it('keeps a file that fails while offline in the queue and warns about it on reopening', async () => {
    vi.spyOn(carabassa, 'itemExists').mockResolvedValue(false)
    vi.spyOn(carabassa, 'addItem').mockImplementation(async (file) => {
      if (file.name === 'b.jpg') {
        goOffline()
        throw new Error('Failed to fetch')
      }
      return {}
    })
    await mountDialog()
    await chooseFiles([image('a.jpg'), image('b.jpg')])

    await uploadAndConfirm()

    expect(resultFor('b.jpg').textContent).toContain('Failed to fetch')
    expect(await pendingNames()).toEqual(['b.jpg'])

    await click(uploadDialog(), 'Close')
    await wrapper.setProps({ modelValue: false })
    await wrapper.setProps({ modelValue: true })

    await vi.waitFor(() => expect(uploadDialog()?.textContent).toContain('Uploads were interrupted.'))
  })

  it('resumes only the pending files that are still in the saved folder', async () => {
    const a = image('a.jpg')
    const b = image('b.jpg')
    const c = image('c.jpg')

    // An upload of a, b and c is interrupted by a lost connection.
    vi.spyOn(carabassa, 'itemExists').mockRejectedValue(new Error('Failed to fetch'))
    goOffline()
    await mountDialog()
    await chooseFiles([a, b, c])
    await uploadAndConfirm()
    expect(await pendingNames()).toEqual(['a.jpg', 'b.jpg', 'c.jpg'])
    wrapper.unmount()
    vi.restoreAllMocks()

    vi.spyOn(carabassa, 'itemExists').mockResolvedValue(false)
    const addItem = vi.spyOn(carabassa, 'addItem').mockResolvedValue({})
    // Later, the saved folder still has a and c, a different b.jpg, and a file never queued.
    const changedB = new File(['edited'], 'b.jpg', { type: 'image/jpeg', lastModified: 2000 })
    window.showDirectoryPicker = vi.fn()
    savedFolder.current = folderWith('Photos', [a, changedB, c, image('d.jpg')])
    await mountDialog()
    await vi.waitFor(() => expect(buttonIn(uploadDialog(), 'Resume now')).toBeTruthy())

    await click(uploadDialog(), 'Resume now')

    await vi.waitFor(() => expect(buttonIn(uploadDialog(), 'Close')).toBeTruthy())
    expect(uploadedNames(addItem)).toEqual(['a.jpg', 'c.jpg'])
    expect(chips()).toEqual(['2 uploaded'])
    expect(window.showDirectoryPicker).not.toHaveBeenCalled()
  })
})
