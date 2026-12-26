import withNuxt from './.nuxt/eslint.config.mjs'

const serverCalls = ['fetch', '$fetch', 'useFetch']
  .map(name => ({ name, message: 'The API is called in service/carabassa.service.js.' }))
const storage = ['localStorage', 'sessionStorage']
  .map(name => ({ name, message: 'The session is saved in stores/auth.ts.' }))

// AGENTS.md says these rules in words
export default withNuxt(
  {
    files: ['**/*.{vue,js,ts}'],
    ignores: ['test/**'],
    rules: {
      'max-lines': ['error', { max: 500, skipBlankLines: true }],
      'no-console': ['error', { allow: ['warn', 'error'] }],
      'no-restricted-globals': ['error', { globals: [...serverCalls, ...storage], checkGlobalObject: true }],
      'vue/no-unused-emit-declarations': 'error',
      'vue/no-unused-properties': 'error',
      'vue/no-unused-refs': 'error'
    }
  },
  {
    files: ['service/carabassa.service.js'],
    rules: {
      'no-restricted-globals': ['error', { globals: storage, checkGlobalObject: true }]
    }
  },
  {
    // It also logs in, as that is how a session begins
    files: ['stores/auth.ts'],
    rules: {
      'no-restricted-globals': 'off'
    }
  }
)
