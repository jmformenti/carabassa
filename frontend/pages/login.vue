<template>
  <div class="login">
    <v-form class="login-form" @submit.prevent="submitForm">
      <img src="/favicon.svg" alt="" width="72" height="72">
      <h1>Carabassa</h1>

      <v-text-field
        v-model="username"
        label="Username"
        name="username"
        autocomplete="username"
        autocapitalize="none"
        prepend-inner-icon="mdi-account-outline"
        hide-details
      />
      <v-text-field
        id="password"
        v-model="password"
        label="Password"
        name="password"
        type="password"
        autocomplete="current-password"
        prepend-inner-icon="mdi-lock-outline"
        hide-details
      />

      <v-alert v-if="errorMessage" type="error">{{ errorMessage }}</v-alert>

      <v-btn type="submit" color="primary" variant="flat" size="large" block :loading="loading">Login</v-btn>
    </v-form>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '~/stores/auth'
import { getDatasetPath } from '~/utils/itemUtils'

useHead({ title: 'Login' })

const username = ref('')
const password = ref('')
const loading = ref(false)
const errorMessage = ref('')
const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

// The page that the user wanted to open. Anyone can write this address in a link, so it has to be
// one of this application: with two slashes it would be another server.
const getWantedPage = () => {
  const { redirect } = route.query
  return typeof redirect === 'string' && /^\/(?![/\\])/.test(redirect) ? redirect : null
}

async function submitForm() {
  if (!username.value || !password.value) {
    errorMessage.value = 'Please enter both username and password.'
    return
  }

  loading.value = true
  errorMessage.value = ''

  try {
    await authStore.login(username.value, password.value)
    const firstPage = authStore.defaultDataset ? getDatasetPath(authStore.defaultDataset) : '/'
    // replace: the login page must not stay in the history, or the back arrow would return to it
    await router.replace(getWantedPage() ?? firstPage)
  } catch (error) {
    if (error.response && error.response.status === 401) {
      errorMessage.value = 'Invalid username or password.'
    } else {
      errorMessage.value = 'An error occurred during login. Please try again.'
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login {
  display: flex;
  align-items: flex-start;
  justify-content: center;
  min-height: 100dvh;
  padding: 12vh 24px 24px;
  background: rgb(var(--v-theme-sidebar));
}
.login-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
  width: 100%;
  max-width: 360px;
}
img {
  align-self: center;
}
h1 {
  margin-bottom: 16px;
  font-size: 1.75rem;
  letter-spacing: -0.02em;
  text-align: center;
}
</style>
