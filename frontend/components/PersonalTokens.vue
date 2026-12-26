<template>
  <section>
    <div class="d-flex align-center mb-2">
      <h3 class="text-title-large text-orange-darken-4 my-0">Personal tokens</h3>
      <v-spacer />
      <v-btn
        color="orange-darken-2"
        variant="tonal"
        prepend-icon="mdi-plus"
        class="ml-2"
        @click="openNewDialog"
      >
        New token
      </v-btn>
    </div>
    <p class="text-body-medium text-grey-darken-1">
      Tokens let an agent or a script use Carabassa without your password. They are read-only.
    </p>

    <v-list v-if="tokens.length">
      <v-list-item
        v-for="token in tokens"
        :key="token.id"
        class="px-0"
      >
        <v-list-item-title class="text-wrap text-break">{{ token.name }}</v-list-item-title>
        <v-list-item-subtitle>
          Created on {{ formatDate(token.createdAt, { dateStyle: 'medium' }) }}
        </v-list-item-subtitle>
        <template #append>
          <v-btn
            variant="text"
            color="orange-darken-4"
            @click="askToRevoke(token)"
          >
            Revoke
          </v-btn>
        </template>
      </v-list-item>
    </v-list>
    <p
      v-else-if="loaded"
      class="text-body-medium mt-4"
    >
      You have no tokens.
    </p>

    <!-- Closed by mistake, the token would be lost -->
    <v-dialog
      v-model="newDialog"
      max-width="460"
      :persistent="creating || created"
    >
      <v-card class="rounded-lg">
        <v-card-title class="text-title-large">New token</v-card-title>
        <v-form
          v-if="!created"
          v-model="valid"
          @submit.prevent="createToken"
        >
          <v-card-text>
            <v-text-field
              v-model="name"
              color="orange-darken-4"
              label="Name"
              prepend-inner-icon="mdi-key"
              :rules="nameRules"
              required
            />
          </v-card-text>
          <v-card-actions>
            <v-spacer />
            <v-btn
              color="orange-darken-4"
              :disabled="creating"
              @click="newDialog = false"
            >
              Cancel
            </v-btn>
            <v-btn
              :disabled="!valid || creating"
              color="orange-darken-4"
              :loading="creating"
              type="submit"
            >
              Create
            </v-btn>
            <v-spacer />
          </v-card-actions>
        </v-form>
        <template v-else>
          <v-card-text>
            <p class="mb-4">Copy it now. You will not be able to see it again.</p>
            <v-textarea
              :model-value="newToken"
              label="Token"
              rows="2"
              auto-grow
              readonly
              hide-details
              @focus="$event.target.select()"
            />
          </v-card-text>
          <v-card-actions>
            <v-spacer />
            <v-btn
              color="orange-darken-4"
              prepend-icon="mdi-content-copy"
              @click="copyToken"
            >
              Copy
            </v-btn>
            <v-btn
              color="orange-darken-4"
              @click="closeNewDialog"
            >
              Close
            </v-btn>
            <v-spacer />
          </v-card-actions>
        </template>
      </v-card>
    </v-dialog>

    <ConfirmDialog
      v-model="revokeDialog"
      title="Revoke token"
      title-class="text-headline-small"
      confirm-text="Revoke"
      :loading="revoking"
      @confirm="revokeToken"
    >
      The token <strong class="text-break">{{ tokenToRevoke?.name }}</strong> will stop working at once.
    </ConfirmDialog>
  </section>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useNuxtApp } from '#app'
import { formatDate } from '~/utils/itemUtils'

const { $carabassa, $notification: notifier } = useNuxtApp()
const { copyText } = useItemActions()

const tokens = ref([])
const loaded = ref(false)

const newDialog = ref(false)
const valid = ref(false)
const name = ref('')
const creating = ref(false)
const created = ref(false)
const newToken = ref('')

const revokeDialog = ref(false)
const tokenToRevoke = ref(null)
const revoking = ref(false)

const nameRules = [
  v => !!v?.trim() || 'Name is required',
  v => v.trim().length <= 100 || 'Name must be at most 100 characters'
]

const loadTokens = async () => {
  try {
    tokens.value = await $carabassa.getMyTokens()
    loaded.value = true
  } catch (err) {
    notifier.alert('Error loading tokens: ' + (err.message || 'Unknown error'))
  }
}

const openNewDialog = () => {
  name.value = ''
  created.value = false
  newDialog.value = true
}

const createToken = async () => {
  creating.value = true
  try {
    const answer = await $carabassa.createMyToken(name.value.trim())
    newToken.value = answer.token
    created.value = true
    await loadTokens()
  } catch (err) {
    notifier.alert('Error creating token: ' + (err.message || 'Unknown error'))
  } finally {
    creating.value = false
  }
}

const copyToken = async () => {
  const copied = await copyText(newToken.value).catch(() => false)
  if (copied) {
    notifier.success('Token copied')
  } else {
    notifier.alert('Could not copy it. Select the text and copy it by hand.')
  }
}

// The token goes away now, and the rest of the dialog when it has faded out
const closeNewDialog = () => {
  newDialog.value = false
  newToken.value = ''
}

const askToRevoke = (token) => {
  tokenToRevoke.value = token
  revokeDialog.value = true
}

const revokeToken = async () => {
  revoking.value = true
  try {
    await $carabassa.revokeMyToken(tokenToRevoke.value.id)
    notifier.success('Token revoked')
    revokeDialog.value = false
    await loadTokens()
  } catch (err) {
    notifier.alert('Error revoking token: ' + (err.message || 'Unknown error'))
  } finally {
    revoking.value = false
  }
}

onMounted(loadTokens)
</script>
