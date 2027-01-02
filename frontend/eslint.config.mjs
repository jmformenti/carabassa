import withNuxt from './.nuxt/eslint.config.mjs'

const callsApi = 'The API is called in service/carabassa.service.js.'
const savesSession = 'The session is saved in stores/auth.ts.'
const colors = 'The colours are the names of the theme in plugins/vuetify.js, so that they are good in light and dark.'
const calls = ['fetch', '$fetch', 'useFetch', 'useLazyFetch']
const storage = ['localStorage', 'sessionStorage']

// The ones of the palette of Vuetify, which are the same in both themes: `grey`, `orange-darken-2`
const PALETTE = '(red|pink|purple|deep-purple|indigo|blue|light-blue|cyan|teal|green|light-green|lime|yellow|amber|' +
  'orange|deep-orange|brown|blue-grey|grey|black|white)'

const noGlobals = (...names) => ['error', {
  globals: names.map(name => ({ name, message: calls.includes(name) ? callsApi : savesSession })),
  checkGlobalObject: true
}]

// AGENTS.md says these rules in words
export default withNuxt(
  {
    files: ['**/*.{vue,js,ts}'],
    rules: {
      'max-lines': ['error', { max: 500, skipBlankLines: true }],
      'no-console': ['error', { allow: ['warn', 'error'] }],
      'no-restricted-globals': noGlobals(...calls, ...storage),
      'no-restricted-imports': ['error', {
        paths: [
          { name: 'ofetch', message: callsApi },
          ...['#app', '#imports', 'nuxt/app'].map(name => ({ name, importNames: calls, message: callsApi }))
        ]
      }],
      'vue/no-restricted-class': ['error', `/^(text|bg)-${PALETTE}\\b/`],
      'vue/no-restricted-static-attribute': ['error',
        { key: '/^(bg-|base-)?color$/', value: `/^(${PALETTE}\\b|#|rgb)/`, message: colors }
      ],
      'vue/no-unused-emit-declarations': 'error',
      'vue/no-unused-properties': 'error',
      'vue/no-unused-refs': 'error'
    }
  },
  {
    files: ['service/carabassa.service.js'],
    rules: {
      'no-restricted-globals': noGlobals(...storage),
      'no-restricted-imports': 'off'
    }
  },
  {
    // It also logs in, as that is how a session begins
    files: ['stores/auth.ts'],
    rules: {
      'no-restricted-globals': noGlobals(...calls.filter(name => name !== '$fetch'))
    }
  },
  {
    // They look at the saved session, and a page can need many
    files: ['test/**'],
    rules: {
      'max-lines': 'off',
      'no-restricted-globals': noGlobals(...calls)
    }
  }
)
