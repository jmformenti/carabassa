<template>
  <v-dialog
    v-model="isOpen"
    max-width="400"
  >
    <v-card>
      <v-card-title :class="[titleClass, { 'text-center': centered }]">{{ title }}</v-card-title>
      <v-card-text v-if="$slots.default">
        <slot />
      </v-card-text>
      <v-card-actions>
        <v-spacer />
        <v-btn
          :color="color"
          :variant="variant"
          @click="isOpen = false"
        >
          Cancel
        </v-btn>
        <v-btn
          :color="confirmColor"
          :variant="variant"
          :loading="loading"
          @click="$emit('confirm')"
        >
          {{ confirmText }}
        </v-btn>
        <v-spacer v-if="centered" />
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
  titleClass: {
    type: String,
    default: ''
  },
  centered: {
    type: Boolean,
    default: false
  },
  color: {
    type: String,
    default: 'orange-darken-2'
  },
  confirmText: {
    type: String,
    default: 'Delete'
  },
  confirmColor: {
    type: String,
    default: 'orange-darken-2'
  },
  variant: {
    type: String,
    default: 'elevated'
  },
  loading: {
    type: Boolean,
    default: false
  }
})

defineEmits(['confirm'])

const isOpen = defineModel({ type: Boolean, default: false })
</script>
