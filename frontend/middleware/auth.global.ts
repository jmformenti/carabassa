import { defineNuxtRouteMiddleware, navigateTo, useRuntimeConfig } from '#app'
import { useAuthStore } from '~/stores/auth'

export default defineNuxtRouteMiddleware((to) => {
  const config = useRuntimeConfig()
  
  // If auth is disabled globally, do nothing
  if (!config.public.authEnabled) {
    return
  }

  // Prevent infinite redirects
  if (to.path === '/login') {
    return
  }

  const authStore = useAuthStore()
  
  // Try to load auth token from local storage on client side
  if (!authStore.isAuthenticated) {
    authStore.loadFromStorage()
  }

  if (!authStore.isAuthenticated) {
    // After the login, it goes on to the page that the visitor wanted
    return navigateTo({ path: '/login', query: to.path === '/' ? {} : { redirect: to.fullPath } })
  }

  // Only ADMIN can access /admin route
  if (to.path.startsWith('/admin') && !authStore.isAdmin) {
    return navigateTo('/')
  }
})
