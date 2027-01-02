<template>
  <v-app>
    <v-main>
      <v-empty-state
        :icon="isNotFound ? 'mdi-map-marker-question-outline' : 'mdi-alert-circle-outline'"
        :title="title"
        :text="isNotFound ? 'This address is not in Carabassa.' : error.message"
        min-height="80vh"
      >
        <template #actions>
          <v-btn color="primary" variant="flat" @click="clearError({ redirect: '/' })">Go to the home page</v-btn>
        </template>
      </v-empty-state>
    </v-main>
  </v-app>
</template>

<script setup>
import { computed } from 'vue'

// Nuxt shows it in place of the whole application
const props = defineProps({
  error: {
    type: Object,
    required: true
  }
})

const isNotFound = computed(() => props.error.statusCode === 404)
const title = computed(() => isNotFound.value ? 'Page not found' : 'Something went wrong')

useHead({ title })
</script>
