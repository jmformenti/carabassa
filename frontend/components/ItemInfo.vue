<template>
  <v-card flat color="grey-lighten-4">
    <v-card-title class="section-header">Information</v-card-title>
    <v-list lines="one" bg-color="transparent" density="compact" class="info-list pt-0 pb-2">
      <v-list-item v-for="row in rows" :key="row.label" class="py-0">
        <template #prepend>
          <v-tooltip :text="row.label" location="top">
            <template #activator="{ props: tooltipProps }">
              <v-icon v-bind="tooltipProps" :icon="row.icon" class="mr-3" />
            </template>
          </v-tooltip>
        </template>
        <div class="text-body-medium">{{ row.text }}</div>
      </v-list-item>
    </v-list>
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
  { label: 'Archive Date', icon: 'mdi-calendar', text: parseTagValue(props.item.archiveTime) },
  { label: 'Upload Date', icon: 'mdi-upload', text: parseTagValue(props.item.creation) },
  { label: 'Type', icon: 'mdi-file', text: props.item.type },
  { label: 'Format', icon: 'mdi-information-outline', text: props.item.format },
  { label: 'Size', icon: 'mdi-harddisk', text: formatSize(props.item.size) }
])
</script>

<style scoped>
.section-header {
  color: rgba(0, 0, 0, 0.6);
}
.info-list :deep(.v-list-item) {
  min-height: 28px !important;
  padding-top: 0 !important;
  padding-bottom: 0 !important;
}
.info-list :deep(.v-list-item__prepend) {
  height: 28px;
}
</style>
