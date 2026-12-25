// The upload queue stores pending files in IndexedDB, which happy-dom lacks,
// and the item list mounts the upload dialog.
import 'fake-indexeddb/auto'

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
