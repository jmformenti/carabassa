import { defineNuxtPlugin } from "nuxt/app"
import { createVuetify } from 'vuetify'
import * as components from 'vuetify/components'
import * as directives from 'vuetify/directives'

// The colours come from the icon: the orange of the pumpkin and the green of its leaves, which
// also tints the greys a little. The components use these names and never a colour by its value,
// so that they can be read in both themes.
const light = {
  dark: false,
  colors: {
    background: '#FFFFFF',
    'on-background': '#1C2118',
    surface: '#FFFFFF',
    'on-surface': '#1C2118',
    'surface-light': '#F1F4EE',
    'surface-variant': '#2C3327',
    'on-surface-variant': '#F1F4EE',
    sidebar: '#F5F7F2',
    'on-sidebar': '#1C2118',
    primary: '#A83E08',
    secondary: '#4B753A',
    favorite: '#FFB92E',
    error: '#B3261E',
    info: '#2E6478',
    success: '#366C22',
    warning: '#8F5A00'
  },
  variables: {
    'border-color': '#1C2118',
    'medium-emphasis-opacity': 0.68
  }
}

const dark = {
  dark: true,
  colors: {
    background: '#11140F',
    'on-background': '#E4E8DE',
    surface: '#1B1F18',
    'on-surface': '#E4E8DE',
    'surface-light': '#252A21',
    'surface-variant': '#DDE3D6',
    'on-surface-variant': '#1C2118',
    sidebar: '#171B14',
    'on-sidebar': '#E4E8DE',
    primary: '#F88718',
    'on-primary': '#2A1300',
    secondary: '#A5C994',
    'on-secondary': '#14240B',
    favorite: '#FFB92E',
    error: '#FFB4A8',
    'on-error': '#5A1108',
    info: '#9CCBE0',
    success: '#A2D58A',
    warning: '#F6C453'
  },
  variables: {
    'border-color': '#E4E8DE',
    'high-emphasis-opacity': 0.95
  }
}

const field = { variant: 'outlined', density: 'comfortable', color: 'primary', rounded: 'lg' }

export default defineNuxtPlugin(nuxtApp => {
  const vuetify = createVuetify({
    components,
    directives,
    theme: {
      defaultTheme: readThemeChoice(),
      themes: { light, dark }
    },
    defaults: {
      VAlert: { variant: 'tonal', rounded: 'lg' },
      VBtn: { rounded: 'lg' },
      VCard: { rounded: 12 },
      VCombobox: field,
      VDialog: { VCard: { rounded: 16 } },
      VEmptyState: { size: 56 },
      VListItem: { prependGap: 16 },
      VSelect: field,
      VTextarea: field,
      VTextField: field
    }
  })

  nuxtApp.vueApp.use(vuetify)
})
