import { useTheme } from 'vuetify'

const THEMES = ['system', 'light', 'dark']
const ONE_YEAR = 365 * 24 * 60 * 60

// In a cookie, as the browser storage is only for the session
const useThemeCookie = () => useCookie('carabassa_theme', { maxAge: ONE_YEAR, sameSite: 'lax' })

// The theme that the user chose in this browser. By default, the one of the system.
export const readThemeChoice = () => {
  const saved = useThemeCookie().value
  return THEMES.includes(saved) ? saved : 'system'
}

export const useThemeChoice = () => {
  const theme = useTheme()
  const cookie = useThemeCookie()
  const themeChoice = ref(readThemeChoice())

  watch(themeChoice, (name) => {
    cookie.value = name
    theme.change(name)
  })

  return { themeChoice }
}
