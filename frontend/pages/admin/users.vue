<template>
  <v-container max-width="1100">
    <div class="d-flex align-center ga-2 mb-4">
      <h2 class="text-headline-small mb-0">User Management</h2>
      <v-spacer />
      <v-btn color="primary" variant="flat" prepend-icon="mdi-plus" @click="openCreateDialog">Add User</v-btn>
    </div>

    <v-card variant="outlined" class="border">
      <v-data-table
        :headers="xs ? headers.filter(({ key }) => !['id', 'createdAt'].includes(key)) : headers"
        :items="users"
        :loading="loading"
        :mobile="xs"
        :hide-default-header="xs"
        :hide-default-footer="users.length <= 10"
      >
        <template #[`item.enabled`]="{ item }">
          <v-chip
            :color="item.enabled ? 'success' : 'error'"
            size="small"
          >
            {{ item.enabled ? 'Active' : 'Disabled' }}
          </v-chip>
        </template>

        <template #[`item.createdAt`]="{ item }">
          {{ formatDate(item.createdAt) }}
        </template>

        <template #[`item.actions`]="{ item }">
          <v-btn
            icon="mdi-pencil"
            variant="text"
            size="small"
            title="Edit"
            :aria-label="`Edit ${item.username}`"
            @click="editUser(item)"
          />
          <v-btn
            v-if="item.username !== 'admin'"
            icon="mdi-delete"
            variant="text"
            size="small"
            title="Delete"
            :aria-label="`Delete ${item.username}`"
            @click="confirmDelete(item)"
          />
        </template>
      </v-data-table>
    </v-card>

    <!-- Create/Edit Dialog -->
    <v-dialog
      v-model="dialog"
      max-width="460"
    >
      <v-card>
        <v-card-title>{{ formTitle }}</v-card-title>

        <v-card-text class="d-flex flex-column ga-2">
          <v-text-field
            v-model="editedItem.username"
            label="Username"
            autocomplete="off"
            required
          />
          <v-text-field
            v-model="editedItem.password"
            label="Password"
            type="password"
            autocomplete="new-password"
            :placeholder="editedIndex === -1 ? '' : '(leave blank to keep current)'"
          />
          <v-select
            v-model="editedItem.role"
            :items="['USER', 'ADMIN', 'TAGGER']"
            label="Role"
            required
          />
          <v-switch
            v-model="editedItem.enabled"
            label="Enabled"
            color="primary"
            hide-details
          />
        </v-card-text>

        <v-card-actions>
          <v-btn @click="close">Cancel</v-btn>
          <v-btn color="primary" variant="flat" :loading="saving" @click="save">Save</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Delete Confirmation -->
    <ConfirmDialog
      v-model="dialogDelete"
      title="Are you sure you want to delete this user?"
      confirm-text="OK"
      :loading="deleting"
      @confirm="deleteUser"
    />
  </v-container>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useDisplay } from 'vuetify'
import { useNuxtApp } from '#app'

useHead({ title: 'Users' })

const { $carabassa, $notification: notifier } = useNuxtApp()

const { xs } = useDisplay()

const loading = ref(false)
const dialog = ref(false)
const dialogDelete = ref(false)
const saving = ref(false)
const deleting = ref(false)
const userToDelete = ref(null)

const users = ref([])
const headers = [
  { title: 'ID', key: 'id' },
  { title: 'Username', key: 'username' },
  { title: 'Role', key: 'role' },
  { title: 'Status', key: 'enabled' },
  { title: 'Created At', key: 'createdAt' },
  { title: 'Actions', key: 'actions', sortable: false }
]

const editedIndex = ref(-1)
const editedItem = ref({
  username: '',
  password: '',
  role: 'USER',
  enabled: true
})
const defaultItem = {
  username: '',
  password: '',
  role: 'USER',
  enabled: true
}

const formTitle = computed(() => {
  return editedIndex.value === -1 ? 'New User' : 'Edit User'
})

const fetchUsers = async () => {
  loading.value = true
  try {
    users.value = await $carabassa.getUsers()
  } catch (err) {
    notifier.alert('Failed to load users: ' + (err.message || 'Unknown error'))
  } finally {
    loading.value = false
  }
}

const openCreateDialog = () => {
  editedIndex.value = -1
  editedItem.value = Object.assign({}, defaultItem)
  dialog.value = true
}

const editUser = (item) => {
  editedIndex.value = users.value.indexOf(item)
  editedItem.value = Object.assign({}, item)
  editedItem.value.password = '' // Don't show hash or current password
  dialog.value = true
}

const confirmDelete = (item) => {
  userToDelete.value = item
  dialogDelete.value = true
}

const close = () => {
  dialog.value = false
  setTimeout(() => {
    editedItem.value = Object.assign({}, defaultItem)
    editedIndex.value = -1
  }, 300)
}

const save = async () => {
  saving.value = true
  try {
    if (editedIndex.value > -1) {
      await $carabassa.updateUser(editedItem.value.id, editedItem.value)
      notifier.success('User updated successfully')
    } else {
      await $carabassa.createUser(editedItem.value)
      notifier.success('User created successfully')
    }
    close()
    await fetchUsers()
  } catch (err) {
    notifier.alert('Error: ' + (err.message || 'Action failed'))
  } finally {
    saving.value = false
  }
}

const deleteUser = async () => {
  deleting.value = true
  try {
    await $carabassa.deleteUser(userToDelete.value.id)
    notifier.success('User deleted successfully')
    dialogDelete.value = false
    await fetchUsers()
  } catch (err) {
    notifier.alert('Error: ' + (err.message || 'Delete failed'))
  } finally {
    deleting.value = false
  }
}

const formatDate = (dateStr) => {
  if (!dateStr) return '-'
  return new Date(dateStr).toLocaleString()
}

onMounted(fetchUsers)
</script>
