import { registerSW } from 'virtual:pwa-register'

export default defineNuxtPlugin(() => {
  if (!('serviceWorker' in navigator)) {
    console.warn('[pwa] Service workers not supported in this browser')
    return
  }

  window.dispatchEvent(new CustomEvent('pwa-sw-register-called'))
  registerSW({
    immediate: true,
    onRegisteredSW (_url, reg) {
      window.dispatchEvent(new CustomEvent('pwa-sw-registered', { detail: { scope: reg?.scope } }))
    },
    onRegisterError (error) {
      console.error('[pwa] Service worker registration failed', error)
      window.dispatchEvent(new CustomEvent('pwa-sw-error', { detail: error }))
    },
  })
})
