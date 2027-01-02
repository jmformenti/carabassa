<template>
  <v-btn
    :icon="isFavorite(item) ? 'mdi-star' : 'mdi-star-outline'"
    variant="text"
    :color="isFavorite(item) ? 'favorite' : undefined"
    :title="isFavorite(item) ? 'Remove favorite' : 'Add favorite'"
    :aria-label="isFavorite(item) ? 'Remove favorite' : 'Add favorite'"
    @click="onFavorite"
  />
  <v-btn
    v-if="withDetails"
    icon="mdi-information-outline"
    variant="text"
    title="Details"
    aria-label="Details"
    :to="getItemPath(item)"
  />
  <v-btn
    icon="mdi-download"
    variant="text"
    title="Download"
    aria-label="Download"
    :href="$carabassa.getItemContentURL(item)"
    target="_blank"
  />
  <v-btn icon="mdi-link" variant="text" title="Copy link" aria-label="Copy link" @click="copyLink(item)" />
  <v-btn
    v-if="deletable"
    icon="mdi-delete"
    variant="text"
    title="Delete"
    aria-label="Delete"
    @click="$emit('delete', item)"
  />
</template>

<script setup>
import { getItemPath } from '~/utils/itemUtils'

const props = defineProps({
  item: {
    type: Object,
    required: true
  },
  // The way to the page of the item, for the places that show only a part of it
  withDetails: {
    type: Boolean,
    default: false
  },
  deletable: {
    type: Boolean,
    default: true
  }
})

const emit = defineEmits(['delete', 'toggle-favorite'])

const { isFavorite, toggleFavorite, copyLink } = useItemActions()

const onFavorite = async () => {
  // While the server answers, the user can go on to another one
  const { item } = props
  await toggleFavorite(item)
  emit('toggle-favorite', item)
}
</script>
