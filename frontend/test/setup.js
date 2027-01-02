// The upload queue stores pending files in IndexedDB, which happy-dom lacks,
// and the item list mounts the upload dialog.
import 'fake-indexeddb/auto'
import { beforeEach } from 'vitest'

// Vuetify reads window.visualViewport to place overlays, so happy-dom needs it
// to open any dialog or menu.
if (!globalThis.visualViewport) {
  const visualViewport = new EventTarget()
  Object.assign(visualViewport, {
    width: 1024,
    height: 768,
    scale: 1,
    offsetLeft: 0,
    offsetTop: 0,
    pageLeft: 0,
    pageTop: 0
  })
  globalThis.visualViewport = visualViewport
}

// Each notification has a timer that hides it after 5 seconds. If it ends just
// after the last test of a file, `window` is not there and the run fails. With
// 0, the notifications have no timer. The app starts after this file is read, so
// it is imported later.
beforeEach(async () => {
  const { useNuxtApp } = await import('#imports')
  useNuxtApp().$notification.options.durations.global = 0
})
