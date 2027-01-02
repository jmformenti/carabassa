<template>
  <v-app>
    <AppNavigation v-if="$route.path !== '/login'" :datasets="datasets" @logout="logout" />

    <v-main>
      <NuxtPage />
    </v-main>

    <v-dialog
      v-model="sessionDialog"
      max-width="420"
    >
      <v-card>
        <v-card-title>Session expiring</v-card-title>
        <v-card-text>
          Your session will expire soon. Do you want to continue?
        </v-card-text>
        <v-card-actions>
          <v-btn @click="logout">Logout</v-btn>
          <v-btn
            color="primary"
            variant="flat"
            :loading="refreshingSession"
            :disabled="refreshingSession"
            @click="refreshSession"
          >
            Continue
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
  </v-app>
</template>

<script>
import { useAuthStore } from '~/stores/auth'
import { getLoginPath } from '~/utils/loginUtils'

export default {
  setup () {
    const datasetStore = useDatasetStore()
    const authStore = useAuthStore()
    return { datasetStore, authStore }
  },

  data () {
    return {
      datasets: [],
      sessionDialog: false,
      sessionWarningTimeout: null,
      sessionExpiryTimeout: null,
      refreshingSession: false
    }
  },

  watch: {
    'authStore.isAuthenticated': {
      immediate: true,
      handler: async function (isAuth) {
        if (!isAuth) {
          this.clearSessionTimers()
          return
        }
        this.scheduleSessionWarning()
        this.datasets = await this.$carabassa.getDatasets()
        await this.initDataset()
        this.datasetStore.datasetsLoaded = true
      }
    }
  },

  beforeUnmount () {
    this.clearSessionTimers()
  },

  methods: {
    logout () {
      this.sessionDialog = false
      this.authStore.logout()
      this.$router.push('/login')
    },
    // The user did not ask for it: after the login, it goes on to the same page
    expireSession () {
      this.sessionDialog = false
      this.authStore.logout()
      this.$router.replace(getLoginPath(this.$route.fullPath))
    },

    async initDataset () {
      if (this.datasets.length === 0) {
        this.datasetStore.dataset = null
        return
      }
      
      const datasetNameFromRoute = this.$route.params.name
      const datasetNameFromQuery = this.$route.query.dataset
      const targetDatasetName = datasetNameFromRoute || datasetNameFromQuery

      if (targetDatasetName) {
        try {
          this.datasetStore.dataset = await this.$carabassa.getDatasetByName(targetDatasetName)
        } catch {
          // Dataset not found for the route name — leave it null so the page shows "not found"
          this.datasetStore.dataset = null
        }
      } else {
        // Only the index page opens it: any other page stays where it is
        const preferredDataset = this.datasets.find(dataset => dataset.name === this.authStore.defaultDataset)
        this.datasetStore.dataset = preferredDataset ?? this.datasets[0]
      }
    },

    getTokenExpMs (token) {
      try {
        const payload = token.split('.')[1]
        const base64 = payload.replace(/-/g, '+').replace(/_/g, '/')
        const json = decodeURIComponent(atob(base64).split('').map(c =>
          '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2)
        ).join(''))
        const data = JSON.parse(json)
        if (!data.exp) return null
        return data.exp * 1000
      } catch {
        return null
      }
    },

    clearSessionTimers () {
      if (this.sessionWarningTimeout) {
        clearTimeout(this.sessionWarningTimeout)
        this.sessionWarningTimeout = null
      }
      if (this.sessionExpiryTimeout) {
        clearTimeout(this.sessionExpiryTimeout)
        this.sessionExpiryTimeout = null
      }
    },

    scheduleSessionWarning () {
      this.clearSessionTimers()
      const token = this.authStore.token
      if (!token) return
      const expMs = this.getTokenExpMs(token)
      if (!expMs) return

      const now = Date.now()
      const msUntilExp = expMs - now
      if (msUntilExp <= 0) {
        this.expireSession()
        return
      }

      const warningMs = Math.max(msUntilExp - 60000, 0)
      this.sessionWarningTimeout = setTimeout(() => {
        this.sessionDialog = true
      }, warningMs)

      this.sessionExpiryTimeout = setTimeout(() => {
        this.expireSession()
      }, msUntilExp)
    },

    async refreshSession () {
      if (this.refreshingSession) return
      this.refreshingSession = true
      try {
        const data = await this.$carabassa.refreshToken()
        this.authStore.setSession(data)
        this.sessionDialog = false
        this.scheduleSessionWarning()
      } catch {
        this.expireSession()
      } finally {
        this.refreshingSession = false
      }
    }
  }
}
</script>
