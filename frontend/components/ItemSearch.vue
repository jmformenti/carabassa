<template>
  <div class="item-search">
    <v-menu
      v-model="menu"
      :close-on-content-click="false"
      location="bottom"
      activator="#search-input"
      max-height="300"
      :open-on-click="false"
      :open-on-focus="false"
      :offset="[0, 5]"
    >
      <template #activator>
        <v-text-field
          id="search-input"
          ref="textField"
          v-model="searchString"
          placeholder="Search"
          aria-label="Search"
          variant="solo-filled"
          bg-color="surface-light"
          rounded="pill"
          flat
          hide-details
          clearable
          persistent-clear
          clear-icon="mdi-close"
          enterkeyhint="search"
          autocomplete="off"
          class="search-field"
          @keyup.enter="onSearch"
          @click:clear="onClear"
          @input="handleInput"
          @click="handleInput"
        >
          <template #prepend-inner>
            <v-btn
              icon="mdi-magnify"
              variant="text"
              size="small"
              title="Search"
              aria-label="Search"
              @click="onSearch"
            />
          </template>

          <template #append-inner>
            <v-btn
              id="search-filters"
              icon="mdi-tune-variant"
              variant="text"
              size="small"
              title="Filters"
              aria-label="Filters"
            />
          </template>
        </v-text-field>
      </template>
      <v-list v-if="suggestions.length > 0" class="pa-0" density="compact" elevation="2">
        <v-virtual-scroll
          :items="suggestions"
          max-height="300"
        >
          <template #default="{ item }">
            <v-list-item
              @click="selectSuggestion(item)"
            >
              <v-list-item-title>{{ item }}</v-list-item-title>
            </v-list-item>
          </template>
        </v-virtual-scroll>
      </v-list>
    </v-menu>

    <!-- Out of the other menu, which would be closed with this one -->
    <v-menu
      v-model="filterMenu"
      activator="#search-filters"
      location="bottom end"
      offset="12"
      width="340"
      max-height="70vh"
    >
      <v-list nav density="compact">
        <v-list-subheader>Add a filter to the search</v-list-subheader>
        <v-list-item
          v-for="filter in filters"
          :key="filter.text"
          :title="filter.description"
          @click="addFilter(filter)"
        >
          <template #append>
            <code>{{ filter.example ?? filter.text }}</code>
          </template>
        </v-list-item>
      </v-list>
    </v-menu>

    <div class="search-order">
      <v-menu>
        <template #activator="{ props: menuProps }">
          <v-btn
            v-bind="menuProps"
            variant="text"
            append-icon="mdi-menu-down"
            title="Order by"
            :aria-label="`Order by ${sortName}`"
          >
            {{ sortName }}
          </v-btn>
        </template>
        <v-list nav density="compact">
          <v-list-item
            v-for="option in sortOptions"
            :key="option.value"
            :title="option.text"
            :active="option.value === localSortField"
            @click="selectSortField(option.value)"
          />
        </v-list>
      </v-menu>
      <v-btn
        :icon="isAscending ? 'mdi-sort-reverse-variant' : 'mdi-sort-variant'"
        variant="text"
        density="comfortable"
        :title="directionName"
        :aria-label="directionName"
        @click="toggleSortDirection"
      />
    </div>
  </div>
</template>

<script setup>
import { ref, watch, nextTick, onMounted, computed } from 'vue'
import { quoteIfNeeded } from '~/utils/itemUtils'

const props = defineProps({
  modelValue: {
    type: String,
    default: ''
  },
  sortField: {
    type: String,
    default: 'archiveTime'
  },
  sortDirection: {
    type: String,
    default: 'desc'
  }
})

const emit = defineEmits(['update:modelValue', 'update:sortField', 'update:sortDirection', 'search'])
const { $carabassa } = useNuxtApp()
const { getTagValues } = useTagValues()

const searchString = ref(props.modelValue)
const localSortField = ref(props.sortField)
const localSortDirection = ref(props.sortDirection || 'desc')
const tagInfos = ref([])
const textField = ref(null)
const menu = ref(false)
const filterMenu = ref(false)
const suggestions = ref([])
const currentTagMatch = ref(null)

const baseSortOptions = [
  { text: 'Date', value: 'archiveTime' },
  { text: 'Upload date', value: 'creation' },
  { text: 'Size', value: 'size' }
]

// The ones that end with a colon wait for a value, as the one of the example
const baseFilters = [
  { text: 'on:', example: 'on:2026-08', description: 'A day, a month or a year' },
  { text: 'from:', example: 'from:2026-08-15', description: 'From a date' },
  { text: 'to:', example: 'to:2026-08-31', description: 'Until a date' },
  { text: 'type:I', description: 'Only photos' },
  { text: 'type:V', description: 'Only videos' }
]
const filters = computed(() => [
  ...baseFilters,
  ...tagInfos.value.filter(tagInfo => tagInfo.showInHelp).map(({ tagName, alias, description }) => ({
    text: `${quoteIfNeeded(alias || tagName)}:`,
    description: description || 'No description'
  }))
])

const sortOptions = computed(() => {
  const sortableTagOptions = tagInfos.value
    .filter((tagInfo) => tagInfo.sortable)
    .map((tagInfo) => ({
      text: tagInfo.alias || tagInfo.tagName,
      value: tagInfo.tagName
    }))

  const merged = [...baseSortOptions, ...sortableTagOptions]
  const seen = new Set()
  return merged.filter((option) => {
    if (seen.has(option.value)) return false
    seen.add(option.value)
    return true
  })
})

const sortName = computed(() =>
  sortOptions.value.find(({ value }) => value === localSortField.value)?.text ?? localSortField.value)
const isAscending = computed(() => localSortDirection.value === 'asc')
const directionName = computed(() => {
  if (['archiveTime', 'creation'].includes(localSortField.value)) return isAscending.value ? 'Oldest first' : 'Newest first'
  return isAscending.value ? 'Ascending order' : 'Descending order'
})

watch(() => props.modelValue, (newVal) => { searchString.value = newVal })
watch(() => props.sortField, (newVal) => { localSortField.value = newVal })
watch(() => props.sortDirection, (newVal) => { localSortDirection.value = newVal })

watch(searchString, (newVal) => emit('update:modelValue', newVal))
watch(localSortField, (newVal) => emit('update:sortField', newVal))
watch(localSortDirection, (newVal) => emit('update:sortDirection', newVal))

const onSearch = () => {
  emit('search')
}

const onClear = async () => {
  menu.value = false
  await nextTick()
  onSearch()
}

const selectSortField = async (field) => {
  localSortField.value = field
  await nextTick()
  onSearch()
}

// Writes the filter after the text. One that is complete is searched at once, and for the others
// the user has to write the value: the ones that the tag already has are offered.
const addFilter = async ({ text }) => {
  filterMenu.value = false
  const isComplete = !text.endsWith(':')
  let written = searchString.value || ''
  // it takes the place of the other type, but the text in quotes is not touched
  if (isComplete) written = written.replace(/("(?:[^"\\]|\\.)*")|(?:^|\s)type:\S*/g, (_, quoted) => quoted ?? '')
  searchString.value = [written.trim(), text].filter(Boolean).join(' ')
  await nextTick()
  if (isComplete) {
    onSearch()
    return
  }
  const input = textField.value.$el.querySelector('input')
  input.focus()
  input.setSelectionRange(searchString.value.length, searchString.value.length)
  handleInput()
}

const loadTagInfos = async () => {
  try {
    const data = await $carabassa.getTagInfos()
    tagInfos.value = Array.isArray(data) ? data : []
  } catch (error) {
    console.warn('Failed to load tag info:', error)
  }
}

const onMountedActions = async () => {
  await loadTagInfos()
}

onMounted(onMountedActions)

const handleInput = async () => {
  await nextTick()
  if (!textField.value) {
    menu.value = false
    return
  }
  const el = textField.value.$el
  if (!el) return
  const input = el.querySelector('input')
  if (!input) return

  const pos = input.selectionStart
  const textBefore = (searchString.value || '').substring(0, pos)

  // Match tagName:partialValue (allow spaces in value)
  const match = textBefore.match(/(?:"([^"]+)"|([\w.]+)):([^:]*)$/)
  if (match) {
    const key = match[1] || match[2]
    let val = match[3]

    // If the value is already quoted, read it as the server does for filtering
    if (val.startsWith('"')) {
      val = val.substring(1).replace(/\\(["\\])/g, '$1')
    }

    // Find tag info
    const tagInfo = (tagInfos.value || []).find(t => t.tagName === key || t.alias === key)
    if (tagInfo && tagInfo.type === 'STRING') {
      try {
        const values = await getTagValues(tagInfo.tagName)

        suggestions.value = values.filter(v =>
          String(v || '').toLowerCase().startsWith(val.toLowerCase())
        )

        if (suggestions.value.length > 0) {
          currentTagMatch.value = {
            tagName: key,
            value: val,
            start: pos - match[3].length,
            end: pos
          }
          menu.value = true
          return
        }
      } catch (err) {
        console.error('Failed to load suggestions:', err)
      }
    }
  }
  menu.value = false
}

const selectSuggestion = (suggestion) => {
  const match = currentTagMatch.value
  if (!match) return

  const text = searchString.value
  searchString.value = text.substring(0, match.start) + quoteIfNeeded(suggestion) + ' ' + text.substring(match.end)
  menu.value = false

  // Refocus input
  nextTick(() => {
    textField.value.$el.querySelector('input').focus()
  })
}

const toggleSortDirection = () => {
  localSortDirection.value = isAscending.value ? 'desc' : 'asc'
  nextTick().then(onSearch)
}
</script>

<style scoped>
/* Its two parts are pieces of the bar of the list, which decides where they go */
.item-search {
  display: contents;
}
.search-field :deep(.v-field) {
  --v-field-padding-start: 6px;
  --v-field-padding-end: 6px;
}
.search-order {
  display: flex;
  align-items: center;
}
code {
  color: rgba(var(--v-theme-on-surface), var(--v-medium-emphasis-opacity));
  font-size: 0.8125rem;
}
</style>
