<template>
  <v-card class="media-container pa-4" flat color="transparent">
    <video
      v-if="isVideo(item)"
      class="media-content"
      :src="$carabassa.getItemContentURL(item)"
      controls
      autoplay
    />
    <div
      v-else
      class="media-wrapper"
      @mousedown="startDrawing"
      @mousemove="draw"
      @mouseup="endDrawing"
      @mouseleave="endDrawing"
      @touchstart.prevent="startDrawing"
      @touchmove.prevent="draw"
      @touchend.prevent="endDrawing"
      @touchcancel.prevent="endDrawing"
    >
      <img
        class="media-content"
        :src="$carabassa.getItemContentURL(item)"
        draggable="false"
        @load="onLoad"
      >
      <svg
        v-if="photo"
        class="drawing-layer"
        :viewBox="`0 0 ${photo.width} ${photo.height}`"
        preserveAspectRatio="none"
      >
        <rect
          v-if="drawnBox"
          v-bind="toRect(drawnBox)"
          fill="rgba(255, 152, 0, 0.2)"
          stroke="rgba(255, 152, 0, 1)"
          :stroke-width="strokeWidth"
        />
        <rect
          v-if="box"
          v-bind="toRect(box)"
          fill="none"
          stroke="rgba(255, 152, 0, 1)"
          :stroke-width="strokeWidth"
          stroke-dasharray="2"
        />
        <rect
          v-for="tag in tags"
          :key="`box-${tag.id}`"
          v-bind="toRect(tag.boundingBox)"
          fill="none"
          stroke="rgba(33, 150, 243, 0.6)"
          :stroke-width="strokeWidth"
        />
        <text
          v-for="tag in tags"
          :key="`label-${tag.id}`"
          :x="tag.boundingBox.minX + strokeWidth"
          :y="tag.boundingBox.minY + fontSize * 1.2"
          fill="rgba(33, 150, 243, 1)"
          :font-size="fontSize"
        >
          {{ tag.label }}
        </text>
      </svg>
    </div>
  </v-card>
</template>

<script setup>
import { computed, ref } from 'vue'
import { isVideo } from '~/utils/itemUtils'

// Shows a photo or a video. On a photo it draws boxes, in pixels of the original one.
defineProps({
  item: {
    type: Object,
    required: true
  },
  // The tags that have a box: { id, label, boundingBox }
  tags: {
    type: Array,
    default: () => []
  },
  // The box of the tag that is being added
  box: {
    type: Object,
    default: null
  }
})

const emit = defineEmits(['draw'])

// The size of the original photo, once it is loaded
const photo = ref(null)
// The two corners of the box while the user draws it
const corners = ref(null)

const strokeWidth = computed(() => Math.max(2, photo.value.width / 400))
const fontSize = computed(() => Math.max(16, photo.value.width / 50))

const drawnBox = computed(() => {
  if (!corners.value) return null
  const { start, end } = corners.value
  return {
    minX: Math.min(start.x, end.x),
    minY: Math.min(start.y, end.y),
    width: Math.abs(start.x - end.x),
    height: Math.abs(start.y - end.y)
  }
})

const toRect = ({ minX, minY, width, height }) => ({ x: minX, y: minY, width, height })

const onLoad = ({ target: { naturalWidth, naturalHeight } }) => {
  photo.value = naturalWidth && naturalHeight ? { width: naturalWidth, height: naturalHeight } : null
}

// Where the mouse or the finger is, in pixels of the original photo
const getPosition = (event) => {
  const { clientX, clientY } = event.touches?.[0] ?? event.changedTouches?.[0] ?? event
  const shown = event.currentTarget.getBoundingClientRect()
  const inside = (value, max) => Math.max(0, Math.min(max, value))
  return {
    x: inside((clientX - shown.left) * photo.value.width / shown.width, photo.value.width),
    y: inside((clientY - shown.top) * photo.value.height / shown.height, photo.value.height)
  }
}

const startDrawing = (event) => {
  if (!photo.value) return
  const start = getPosition(event)
  corners.value = { start, end: start }
}

const draw = (event) => {
  if (corners.value) corners.value.end = getPosition(event)
}

const endDrawing = (event) => {
  if (!corners.value) return
  draw(event)
  const drawn = drawnBox.value
  corners.value = null
  if (drawn.width > 1 && drawn.height > 1) emit('draw', drawn)
}
</script>

<style scoped>
.media-container {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 400px;
}
.media-wrapper {
  position: relative;
  display: inline-block;
  line-height: 0;
  touch-action: none;
}
.media-content {
  max-width: 100%;
  max-height: 70vh;
  display: block;
}
.drawing-layer {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
.drawing-layer text {
  text-shadow: 0 0 2px white;
  font-weight: bold;
}
</style>
