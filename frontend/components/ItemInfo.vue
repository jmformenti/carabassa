<template>
  <v-card variant="flat" color="surface-light">
    <v-card-title>Information</v-card-title>
    <v-card-text>
      <dl class="info-list">
        <template v-for="row in rows" :key="row.label">
          <dt>{{ row.label }}</dt>
          <dd>{{ row.text }}</dd>
        </template>
      </dl>
    </v-card-text>
  </v-card>
</template>

<script setup>
import { computed } from 'vue'
import { formatSize, parseTagValue } from '~/utils/itemUtils'

const props = defineProps({
  item: {
    type: Object,
    required: true
  }
})

const rows = computed(() => [
  { label: 'Date', text: parseTagValue(props.item.archiveTime) },
  { label: 'Uploaded', text: parseTagValue(props.item.creation) },
  { label: 'Type', text: props.item.type },
  { label: 'Format', text: props.item.format },
  { label: 'Size', text: formatSize(props.item.size) }
])
</script>

<style scoped>
.info-list {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 8px 24px;
  margin: 0;
}
dt {
  color: rgba(var(--v-theme-on-surface), var(--v-medium-emphasis-opacity));
}
dd {
  margin: 0;
}
</style>
