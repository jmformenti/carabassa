<template>
  <v-dialog
    v-model="isOpen"
    max-width="420"
  >
    <v-card>
      <v-card-title class="text-wrap">{{ title }}</v-card-title>
      <v-card-text v-if="$slots.default">
        <slot />
      </v-card-text>
      <v-card-actions>
        <v-btn @click="isOpen = false">Cancel</v-btn>
        <v-btn
          color="error"
          variant="flat"
          :loading="loading"
          @click="$emit('confirm')"
        >
          {{ confirmText }}
        </v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup>
// The question before deleting something. Its text is the content of the component.
defineProps({
  title: {
    type: String,
    required: true
  },
  confirmText: {
    type: String,
    default: 'Delete'
  },
  loading: {
    type: Boolean,
    default: false
  }
})

defineEmits(['confirm'])

const isOpen = defineModel({ type: Boolean, default: false })
</script>
