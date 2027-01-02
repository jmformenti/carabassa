import { defineNuxtConfig } from 'nuxt/config'

// https://nuxt.com/docs/api/configuration/nuxt-config

export default defineNuxtConfig({
  compatibilityDate: '2026-01-30',
  ssr: false,
  app: {
    head: {
      title: 'Carabassa',
      meta: [
        // Until the app starts, the page already has the background of the theme of the system
        { name: 'color-scheme', content: 'light dark' },
        { name: 'theme-color', content: '#ffffff' },
        { name: 'apple-mobile-web-app-capable', content: 'yes' },
        { name: 'apple-mobile-web-app-status-bar-style', content: 'default' }
      ],
      link: [
        { rel: 'icon', type: 'image/svg+xml', href: '/favicon.svg' },
        { rel: 'manifest', href: '/manifest.webmanifest' },
        { rel: 'apple-touch-icon', href: '/icons/apple-touch-icon.png' }
      ]
    }
  },
  runtimeConfig: {
    public: {
      // to override, export NUXT_PUBLIC_API_BASE_URL
      apiBaseUrl: 'http://localhost:8080',
      appVersion: '',
      authEnabled: true
    }
  },
  css: [
    'vuetify/styles',
    '@mdi/font/css/materialdesignicons.min.css',
    '@fontsource-variable/figtree',
    'awesome-notifications/dist/style.css',
    '~/assets/main.css',
  ],
  build: {
    transpile: ['vuetify'],
  },
  imports: {
    dirs: ['stores'],
  },
  plugins: [
    '~/plugins/pwa.client',
  ],
  modules: ['@pinia/nuxt', '@vite-pwa/nuxt', '@nuxt/eslint'],
  pwa: {
    registerType: 'autoUpdate',
    devOptions: {
      enabled: true
    },
    manifest: {
      name: 'Carabassa',
      short_name: 'Carabassa',
      description: 'Carabassa dataset tagging tool',
      theme_color: '#ffffff',
      background_color: '#ffffff',
      display: 'standalone',
      start_url: '/',
      scope: '/',
      icons: [
        {
          src: '/icons/icon-192.png',
          sizes: '192x192',
          type: 'image/png',
          purpose: 'any'
        },
        {
          src: '/icons/icon-192-maskable.png',
          sizes: '192x192',
          type: 'image/png',
          purpose: 'maskable'
        },
        {
          src: '/icons/icon-512.png',
          sizes: '512x512',
          type: 'image/png',
          purpose: 'any'
        },
        {
          src: '/icons/icon-512-maskable.png',
          sizes: '512x512',
          type: 'image/png',
          purpose: 'maskable'
        }
      ]
    },
    generateSW: {
      navigateFallback: '/',
      navigateFallbackDenylist: [/^\/(api|h2)\//],
      globIgnores: ['**/node_modules/**/*', '200.html', '404.html', '*/**/index.html']
    }
  },
  vite: {
    define: {
      'process.env.DEBUG': false,
    },
  }
})
