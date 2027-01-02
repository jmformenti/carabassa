<template>
  <div>
    <div v-if="loading && items.length === 0" class="item-grid">
      <section class="item-group" style="--items: 100">
        <div v-for="n in 24" :key="n" class="item-placeholder" />
      </section>
    </div>

    <div v-else class="item-grid">
      <section v-for="day in days" :key="day.key" class="item-group" :style="{ '--items': day.items.length }">
        <h3 v-if="dateField" class="item-day" :title="formatDate(day.date)">{{ formatDay(day.date) }}</h3>
        <ItemTile
          v-for="item in day.items"
          :key="item.id"
          :item="item"
          :selectable="selectable"
          :selecting="selecting"
          :selected="selectedItems.includes(item.id)"
          @select="emit('select', $event)"
          @toggle-select="emit('toggle-select', $event)"
          @toggle-favorite="emit('toggle-favorite', $event)"
          @delete="emit('delete', $event)"
        />
      </section>
    </div>

    <div class="text-body-medium text-medium-emphasis text-center mt-6">
      <v-progress-circular v-if="loading && items.length > 0" indeterminate color="primary" />
      <template v-else-if="moreFailed">
        Could not load more items.
        <v-btn variant="text" color="primary" @click="emit('retry')">Retry</v-btn>
      </template>
      <template v-else-if="leftItems > 0">{{ leftItems }} items left</template>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { formatDate, formatDay, groupByDay } from '~/utils/itemUtils'

const props = defineProps({
  items: {
    type: Array,
    required: true
  },
  // The date that the items are ordered by, to put together the ones of each day
  dateField: {
    type: String,
    default: ''
  },
  loading: {
    type: Boolean,
    default: false
  },
  leftItems: {
    type: Number,
    default: 0
  },
  moreFailed: {
    type: Boolean,
    default: false
  },
  selectable: {
    type: Boolean,
    default: false
  },
  selecting: {
    type: Boolean,
    default: false
  },
  selectedItems: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['select', 'toggle-select', 'delete', 'toggle-favorite', 'retry'])

const days = computed(() => props.dateField
  ? groupByDay(props.items, props.dateField)
  : [{ key: 'all', items: props.items }])
</script>

<style scoped>
/* Each day takes the columns that it needs, and the next one goes beside it when there is space.
   The columns are the ones of the page, so that the photos of all the days are in line. */
.item-grid {
  --columns: 3;
  --gap: 2px;
  display: grid;
  grid-template-columns: repeat(var(--columns), minmax(0, 1fr));
  gap: 20px var(--gap);
}
.item-group {
  grid-column: span min(var(--items), var(--columns));
  display: grid;
  grid-template-columns: subgrid;
  align-content: start;
  row-gap: var(--gap);
}
.item-day {
  grid-column: 1 / -1;
  overflow: hidden;
  margin: 0;
  padding-block: 4px;
  font-size: 0.875rem;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.item-placeholder {
  aspect-ratio: 1;
  border-radius: 6px;
  background: rgb(var(--v-theme-surface-light));
  animation: wait 1.2s ease-in-out infinite alternate;
}
@keyframes wait {
  to { opacity: 0.4; }
}

/* In a phone the photos go from side to side */
@media (max-width: 599px) {
  .item-grid {
    margin-inline: calc(-1 * var(--page-padding));
  }
  .item-day {
    padding-inline: var(--page-padding);
  }
  .item-placeholder {
    border-radius: 0;
  }
}
@media (min-width: 600px) { .item-grid { --columns: 5; --gap: 6px; } }
@media (min-width: 840px) { .item-grid { --columns: 6; } }
@media (min-width: 1400px) { .item-grid { --columns: 7; } }
@media (min-width: 1600px) { .item-grid { --columns: 8; } }
@media (min-width: 1800px) { .item-grid { --columns: 9; } }
@media (min-width: 2100px) { .item-grid { --columns: 11; } }
@media (min-width: 2500px) { .item-grid { --columns: 13; } }
@media (min-width: 3000px) { .item-grid { --columns: 16; } }
</style>
