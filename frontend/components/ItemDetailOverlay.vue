<template>
  <v-dialog
    :model-value="modelValue"
    fullscreen
    transition="fade-transition"
    @update:model-value="$emit('update:modelValue', $event)"
  >
    <v-card v-if="item" theme="dark" rounded="0" class="overlay-card">
      <v-btn
        icon="mdi-close"
        variant="text"
        title="Close"
        aria-label="Close"
        @click="$emit('update:modelValue', false)"
      />
      <div class="viewer-name">
        <v-card-title class="pa-0">{{ item.filename }}</v-card-title>
        <v-card-subtitle class="pa-0">{{ formatDate(item.archiveTime) }}</v-card-subtitle>
      </div>

      <div
        class="viewer-media"
        @touchstart.passive="onTouchStart"
        @touchmove.passive="onTouchMove"
        @touchend="onTouchEnd"
        @touchcancel="onTouchCancel"
      >
        <video
          v-if="isVideo(item)"
          :key="item.id"
          :src="$carabassa.getItemContentURL(item)"
          controls
          autoplay
        />
        <!-- The small photo of the list is there until the big one comes -->
        <v-img
          v-else
          :key="item.id"
          :src="$carabassa.getItemContentURL(item)"
          :lazy-src="$carabassa.getItemThumbnailURL(item)"
          :alt="item.filename"
          eager
        />
        <v-btn
          v-if="hasPrevious"
          icon="mdi-chevron-left"
          rounded="circle"
          class="nav-btn prev-btn"
          title="Previous"
          aria-label="Previous"
          @click="$emit('previous')"
        />
        <v-btn
          v-if="hasNext"
          icon="mdi-chevron-right"
          rounded="circle"
          class="nav-btn next-btn"
          title="Next"
          aria-label="Next"
          @click="$emit('next')"
        />
      </div>

      <div class="viewer-actions">
        <ItemActions
          :item="item"
          :deletable="deletable"
          with-details
          @delete="$emit('delete', $event)"
          @toggle-favorite="$emit('toggle-favorite', $event)"
        />
      </div>
    </v-card>
  </v-dialog>
</template>

<script setup>
import { isVideo, formatDate } from '~/utils/itemUtils'

const props = defineProps({
  modelValue: {
    type: Boolean,
    default: false
  },
  item: {
    type: Object,
    default: null
  },
  hasPrevious: {
    type: Boolean,
    default: false
  },
  hasNext: {
    type: Boolean,
    default: false
  },
  deletable: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['update:modelValue', 'previous', 'next', 'delete', 'toggle-favorite'])

const touchState = ref({
  active: false,
  startX: 0,
  startY: 0,
  lastX: 0,
  lastY: 0
})

const swipeThreshold = 50
const swipeAngleRatio = 1.5

const onTouchStart = (event) => {
  // with the photo enlarged, the finger moves it
  if (!event.touches || event.touches.length !== 1 || window.visualViewport.scale > 1) return
  const touch = event.touches[0]
  touchState.value = {
    active: true,
    startX: touch.clientX,
    startY: touch.clientY,
    lastX: touch.clientX,
    lastY: touch.clientY
  }
}

const onTouchMove = (event) => {
  if (!touchState.value.active || !event.touches || event.touches.length !== 1) return
  const touch = event.touches[0]
  touchState.value.lastX = touch.clientX
  touchState.value.lastY = touch.clientY
}

const onTouchEnd = () => {
  if (!touchState.value.active) return
  const { startX, startY, lastX, lastY } = touchState.value
  touchState.value.active = false

  const deltaX = lastX - startX
  const deltaY = lastY - startY
  if (deltaY > swipeThreshold * 2 && deltaY > Math.abs(deltaX) * swipeAngleRatio) {
    emit('update:modelValue', false)
    return
  }
  if (Math.abs(deltaX) < swipeThreshold) return
  if (Math.abs(deltaX) < Math.abs(deltaY) * swipeAngleRatio) return

  if (deltaX > 0 && props.hasPrevious) {
    emit('previous')
  } else if (deltaX < 0 && props.hasNext) {
    emit('next')
  }
}

const onTouchCancel = () => {
  touchState.value.active = false
}
</script>

<style scoped>
.overlay-card {
  display: grid !important;
  grid-template:
    "close name  actions" auto
    "media media media" minmax(0, 1fr)
    / auto minmax(0, 1fr) auto;
  align-items: center;
  height: 100%;
  background: #000;
}
.overlay-card > .v-btn {
  margin: 8px;
}
.viewer-name .v-card-title {
  font-size: 1rem;
  font-weight: 600;
}
.viewer-media {
  grid-area: media;
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
}
.viewer-media .v-img {
  height: 100%;
}
.viewer-media video {
  max-width: 100%;
  max-height: 100%;
}
.viewer-actions {
  grid-area: actions;
  display: flex;
  padding-inline: 8px;
}
.nav-btn {
  position: absolute;
  top: calc(50% - 24px);
  background: rgba(0, 0, 0, 0.45);
  color: #fff;
}
.prev-btn {
  left: 12px;
}
.next-btn {
  right: 12px;
}

/* In a phone the actions are at the bottom, near the thumb, and the next photo comes with the
   finger: the buttons are smaller, for the ones who do not know it */
@media (max-width: 599px) {
  .overlay-card {
    grid-template:
      "close name" auto
      "media media" minmax(0, 1fr)
      "actions actions" auto
      / auto minmax(0, 1fr);
  }
  .viewer-actions {
    justify-content: space-around;
    padding-block: 8px;
  }
  .prev-btn {
    left: 4px;
  }
  .next-btn {
    right: 4px;
  }
}
</style>
