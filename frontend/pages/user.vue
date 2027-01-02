<template>
  <v-container class="page-narrow">
    <h2 class="text-headline-small mb-4">Profile</h2>

    <v-card variant="flat" color="surface-light" class="mb-10">
      <v-card-text class="d-flex flex-wrap align-center ga-4">
        <v-avatar color="secondary" size="56" class="text-headline-small">
          {{ (authStore.username ?? '').charAt(0).toUpperCase() }}
        </v-avatar>
        <div>
          <div class="text-title-large">{{ authStore.username }}</div>
          <div class="text-body-medium text-medium-emphasis">Role: {{ authStore.role || 'Unknown' }}</div>
        </div>
        <v-spacer />
        <v-btn variant="tonal" prepend-icon="mdi-lock-outline" @click="dialog = true">Change password</v-btn>
      </v-card-text>

      <v-divider />

      <v-card-text class="d-flex flex-wrap align-center ga-2 py-3">
        Default dataset:
        <v-btn variant="text" color="primary" append-icon="mdi-pencil" @click="openDefaultDatasetDialog">
          {{ authStore.defaultDataset || 'Not set' }}
        </v-btn>
      </v-card-text>
    </v-card>

    <PersonalTokens v-if="authEnabled" />

    <v-dialog v-model="dialog" max-width="460">
      <v-card>
        <v-card-title>Change Password</v-card-title>
        <v-form
          ref="form"
          v-model="valid"
          lazy-validation
          @submit.prevent="updatePassword"
        >
          <v-card-text>
            <v-text-field
              v-model="password"
              label="New Password"
              prepend-inner-icon="mdi-lock-outline"
              type="password"
              autocomplete="new-password"
              :rules="passwordRules"
              required
              class="mb-2"
            />
            <v-text-field
              ref="confirmPasswordField"
              v-model="confirmPassword"
              label="Confirm New Password"
              prepend-inner-icon="mdi-lock-check-outline"
              type="password"
              autocomplete="new-password"
              :rules="confirmPasswordRules"
              required
            />
          </v-card-text>
          <v-card-actions>
            <v-spacer />
            <v-btn @click="dialog = false">Cancel</v-btn>
            <v-btn :disabled="!valid" color="primary" variant="flat" :loading="loading" type="submit">Update</v-btn>
          </v-card-actions>
        </v-form>
      </v-card>
    </v-dialog>

    <v-dialog v-model="defaultDatasetDialog" max-width="460">
      <v-card>
        <v-card-title>Default Dataset</v-card-title>
        <v-card-text>
          <v-select
            v-model="defaultDataset"
            :items="datasets"
            item-title="name"
            item-value="name"
            label="Dataset shown after login"
            clearable
          />
        </v-card-text>
        <v-card-actions>
          <v-btn @click="defaultDatasetDialog = false">Cancel</v-btn>
          <v-btn
            color="primary"
            variant="flat"
            :loading="savingDefaultDataset"
            :disabled="savingDefaultDataset"
            @click="updateDefaultDataset"
          >
            Save
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
  </v-container>
</template>

<script setup>
import { ref, watch, onMounted } from 'vue'
import { useAuthStore } from '~/stores/auth'
import { useNuxtApp } from '#app'

useHead({ title: 'Profile' })

const { authEnabled } = useRuntimeConfig().public
const authStore = useAuthStore()
const { $carabassa, $notification: notifier } = useNuxtApp()

const form = ref(null)
const confirmPasswordField = ref(null)
const valid = ref(true)
const loading = ref(false)
const dialog = ref(false)
const defaultDatasetDialog = ref(false)
const password = ref('')
const confirmPassword = ref('')
const datasets = ref([])
const defaultDataset = ref(authStore.defaultDataset || null)
const savingDefaultDataset = ref(false)

const passwordRules = [
  v => !!v || 'Password is required',
  v => (v && v.length >= 4) || 'Password must be at least 4 characters'
]

const confirmPasswordRules = [
  v => !!v || 'Confirmation is required',
  v => v === password.value || 'Passwords must match'
]

watch(password, () => {
  if (confirmPassword.value) {
    confirmPasswordField.value?.validate()
  }
}, { flush: 'post' })

const updatePassword = async () => {
  loading.value = true
  try {
    await $carabassa.changeMyPassword(password.value)
    notifier.success('Password updated successfully')
    if (form.value) {
      form.value.reset()
    }
    dialog.value = false
  } catch (err) {
    notifier.alert('Error updating password: ' + (err.message || 'Unknown error'))
  } finally {
    loading.value = false
  }
}

const loadDatasets = async () => {
  try {
    datasets.value = await $carabassa.getDatasets()
  } catch (err) {
    notifier.alert('Error loading datasets: ' + (err.message || 'Unknown error'))
  }
}

const updateDefaultDataset = async () => {
  savingDefaultDataset.value = true
  try {
    await $carabassa.changeMyDefaultDataset(defaultDataset.value || null)
    authStore.setSession({ ...authStore.$state, defaultDataset: defaultDataset.value })
    notifier.success('Default dataset updated successfully')
    defaultDatasetDialog.value = false
  } catch (err) {
    notifier.alert('Error updating default dataset: ' + (err.message || 'Unknown error'))
  } finally {
    savingDefaultDataset.value = false
  }
}

const openDefaultDatasetDialog = () => {
  defaultDataset.value = authStore.defaultDataset || null
  defaultDatasetDialog.value = true
}

onMounted(() => {
  loadDatasets()
})
</script>
