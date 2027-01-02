<template>
  <div
    class="item-tile"
    :class="{ 'item-tile--selecting': selecting, 'item-tile--selected': selected }"
    :data-id="item.id"
    :title="label"
  >
    <a :href="itemPath" :aria-label="label" @click="open">
      <v-img :src="$carabassa.getItemThumbnailURL(item)" :aspect-ratio="1" cover class="item-tile-photo">
        <v-icon v-if="isVideo(item)" icon="mdi-play-circle" size="36" class="item-tile-video" />
      </v-img>
    </a>

    <button
      v-if="selectable"
      type="button"
      role="checkbox"
      class="selection-overlay"
      :aria-checked="selected"
      aria-label="Select"
      @click="$emit('toggle-select', item)"
    >
      <v-icon :icon="selected ? 'mdi-check-circle' : 'mdi-checkbox-blank-circle-outline'" size="24" />
    </button>

    <button
      type="button"
      class="favorite-overlay"
      :class="{ 'favorite-active': isFavorite(item) }"
      :title="isFavorite(item) ? 'Remove favorite' : 'Add favorite'"
      :aria-label="isFavorite(item) ? 'Remove favorite' : 'Add favorite'"
      :disabled="selecting"
      @click="onFavorite"
    >
      <v-icon :icon="isFavorite(item) ? 'mdi-star' : 'mdi-star-outline'" size="22" />
    </button>

    <div v-if="!selecting" class="actions-overlay">
      <NuxtLink :to="itemPath" title="Details" aria-label="Details">
        <v-icon icon="mdi-information-outline" size="20" />
      </NuxtLink>
      <a :href="$carabassa.getItemContentURL(item)" target="_blank" title="Download" aria-label="Download">
        <v-icon icon="mdi-download" size="20" />
      </a>
      <button type="button" title="Copy link" aria-label="Copy link" @click="copyLink(item)">
        <v-icon icon="mdi-link" size="20" />
      </button>
      <button v-if="selectable" type="button" title="Delete" aria-label="Delete" @click="$emit('delete', item)">
        <v-icon icon="mdi-delete" size="20" />
      </button>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { formatDate, getItemPath, isVideo } from '~/utils/itemUtils'

// An item of the list. Its actions are shown with the mouse over it: on a phone they are in the
// viewer, that opens with a touch.
const props = defineProps({
  item: {
    type: Object,
    required: true
  },
  // It can be selected, and deleted
  selectable: {
    type: Boolean,
    default: false
  },
  // The user is selecting items: a click selects this one, and does not open it
  selecting: {
    type: Boolean,
    default: false
  },
  selected: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['select', 'toggle-select', 'toggle-favorite', 'delete'])

const { isFavorite, toggleFavorite, copyLink } = useItemActions()

const itemPath = computed(() => getItemPath(props.item))
const label = computed(() =>
  [props.item.filename, formatDate(props.item.archiveTime, { dateStyle: 'medium' })].filter(Boolean).join(' · '))

// It is a link to the page of the item, so that the browser can open it in another tab
const open = (event) => {
  if (event.ctrlKey || event.metaKey || event.shiftKey) return
  event.preventDefault()
  if (props.selecting) emit('toggle-select', props.item)
  else emit('select', props.item)
}

const onFavorite = async () => {
  await toggleFavorite(props.item)
  emit('toggle-favorite', props.item)
}
</script>

<style scoped>
.item-tile {
  position: relative;
  overflow: hidden;
  border-radius: 6px;
  background: rgb(var(--v-theme-surface-light));
}
.item-tile > a {
  display: block;
}
.item-tile-photo {
  transition: transform 0.15s, border-radius 0.15s;
}
.item-tile--selected {
  background: rgba(var(--v-theme-primary), 0.25);
}
.item-tile--selected .item-tile-photo {
  transform: scale(0.82);
  border-radius: 8px;
}
.item-tile-video {
  position: absolute;
  inset: 0;
  margin: auto;
  color: #fff;
  filter: drop-shadow(0 1px 3px rgba(0, 0, 0, 0.6));
}

/* The buttons over the photo. A shadow makes them visible on any photo. */
.item-tile button,
.actions-overlay > a {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  border: 0;
  background: none;
  color: #fff;
  cursor: pointer;
  filter: drop-shadow(0 1px 2px rgba(0, 0, 0, 0.7));
  text-decoration: none;
  transition: opacity 0.15s, transform 0.15s;
}
.item-tile button:hover,
.actions-overlay > a:hover {
  transform: scale(1.15);
}
.selection-overlay,
.favorite-overlay {
  position: absolute;
  top: 0;
  width: 36px;
  height: 36px;
  opacity: 0;
}
.selection-overlay {
  left: 0;
}
.favorite-overlay {
  right: 0;
}
.item-tile .favorite-active {
  color: rgb(var(--v-theme-favorite));
  opacity: 1;
}
.item-tile--selected .selection-overlay {
  background: radial-gradient(circle, rgb(var(--v-theme-surface)) 8px, transparent 9px);
  color: rgb(var(--v-theme-primary));
  filter: none;
}
.actions-overlay {
  position: absolute;
  inset: auto 0 0;
  display: flex;
  justify-content: space-evenly;
  padding: 20px 4px 6px;
  background: linear-gradient(to top, rgba(0, 0, 0, 0.7), transparent);
  opacity: 0;
  transition: opacity 0.15s;
}
.actions-overlay > * {
  width: 32px;
  height: 32px;
}

/* They come with the mouse or with the keyboard */
@media (hover: hover) {
  .item-tile:hover :is(.selection-overlay, .favorite-overlay, .actions-overlay) {
    opacity: 1;
  }
}
.item-tile:has(:focus-visible) :is(.selection-overlay, .favorite-overlay, .actions-overlay) {
  opacity: 1;
}
.item-tile :focus-visible {
  outline: 3px solid rgb(var(--v-theme-primary));
  outline-offset: -3px;
}

/* A finger that wants to open the photo must not touch a button that it does not see */
@media (hover: none) {
  .item-tile :is(.selection-overlay, .favorite-overlay, .actions-overlay) {
    pointer-events: none;
  }
}

/* While selecting, the whole photo is the button, and the star only says that it is a favorite */
.item-tile--selecting .selection-overlay {
  opacity: 1;
}
.item-tile--selecting .favorite-overlay {
  pointer-events: none;
}
.item-tile--selecting .favorite-overlay:not(.favorite-active) {
  display: none;
}

@media (max-width: 599px) {
  .item-tile {
    border-radius: 0;
  }
}
</style>
