import { defineNuxtPlugin } from "nuxt/app"
import AWN from "awesome-notifications"

export default defineNuxtPlugin(nuxtApp => {
  const globalOptions = {
    icons: {
      // The class `fa` is not Font Awesome: the styles of awesome-notifications
      // use it for the size and the colour of the icon.
      prefix: "<i class='fa mdi mdi-",
      tip: 'help-circle',
      info: 'information',
      success: 'check-circle',
      warning: 'alert-circle',
      alert: 'alert',
      async: 'cog mdi-spin',
      confirm: 'alert'
    }
  }

  nuxtApp.provide('notification', new AWN(globalOptions))
})
