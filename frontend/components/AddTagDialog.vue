<template>
  <v-dialog v-model="isOpen" max-width="500px">
    <v-card>
      <v-card-title>
        <span class="text-headline-small">Add Tag</span>
      </v-card-title>
      <v-card-text>
        <v-form ref="form">
          <v-combobox
            v-model="nameSelection"
            :items="nameOptions"
            item-title="title"
            item-value="value"
            :return-object="true"
            label="Name"
            :rules="[rules.required]"
            required
            variant="underlined"
            hint="You can type a new name to create a custom tag."
            persistent-hint
            @update:model-value="selectName"
          >
            <template #item="{ props: optionProps, internalItem: option }">
              <v-list-item v-bind="optionProps" :title="undefined" :subtitle="undefined">
                <v-list-item-title>{{ option.title }}</v-list-item-title>
                <v-list-item-subtitle v-if="option.raw?.description" class="text-body-small">
                  {{ option.raw.description }}
                </v-list-item-subtitle>
              </v-list-item>
            </template>
          </v-combobox>
          <v-select
            v-model="type"
            :items="TYPES"
            label="Type"
            variant="underlined"
            required
            :disabled="!!fixedType"
          />

          <div v-if="type === 'BOOLEAN'">
            <v-switch v-model="value" color="primary" inset hide-details />
          </div>

          <div v-else-if="type === 'DATE'">
            <v-menu
              v-model="isCalendarOpen"
              :close-on-content-click="false"
              transition="scale-transition"
              offset-y
              min-width="auto"
            >
              <template #activator="{ props: menuProps }">
                <v-text-field
                  v-model="value"
                  label="Value"
                  prepend-icon="mdi-calendar"
                  readonly
                  v-bind="menuProps"
                  variant="underlined"
                  :rules="[rules.required]"
                />
              </template>
              <v-date-picker v-model="day" color="primary" @update:model-value="selectDay" />
            </v-menu>
          </div>

          <div v-else>
            <v-combobox
              v-if="offersValues"
              v-model="value"
              :items="knownValues"
              label="Value"
              :rules="[rules.required]"
              required
              variant="underlined"
              clearable
              :loading="loadingValues"
              hint="Pick an existing value or type a new one."
              persistent-hint
            />
            <v-text-field
              v-else
              v-model="value"
              label="Value"
              :rules="type === 'NUMBER' ? [rules.required, rules.numeric] : [rules.required]"
              required
              variant="underlined"
            />
          </div>

          <div v-if="!isVideo(item)" class="mt-4">
            <div class="text-body-small text-medium-emphasis d-flex align-center">
              Bounding Box
              <v-spacer />
              <v-btn v-if="box" icon="mdi-delete" size="x-small" variant="text" color="error" @click="box = null" />
            </div>
            <div v-if="box" class="text-body-medium border pa-2 rounded bg-grey-lighten-4">
              X: {{ roundedBox.minX }},
              Y: {{ roundedBox.minY }},
              W: {{ roundedBox.width }},
              H: {{ roundedBox.height }}
            </div>
            <div v-else class="text-body-small italic font-italic">
              The whole photo. For a part of it, use "Tag a region" instead.
            </div>
          </div>
        </v-form>
      </v-card-text>
      <v-card-actions>
        <v-spacer />
        <v-btn color="primary" variant="text" @click="close">Cancel</v-btn>
        <v-btn color="primary" variant="text" :loading="saving" @click="save">Save</v-btn>
      </v-card-actions>
    </v-card>
  </v-dialog>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { isVideo } from '~/utils/itemUtils'

const TYPES = [
  { title: 'String', value: 'STRING' },
  { title: 'Boolean', value: 'BOOLEAN' },
  { title: 'Date', value: 'DATE' },
  { title: 'Number', value: 'NUMBER' }
]

const rules = {
  required: value => !!value || 'Required.',
  numeric: value => !isNaN(parseFloat(value)) && isFinite(value) || 'Must be a number.'
}

const props = defineProps({
  item: {
    type: Object,
    required: true
  },
  // The definitions of all the tags, and the ones that the user can choose
  tagInfos: {
    type: Array,
    default: () => []
  },
  publicTagInfos: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits(['added'])
const isOpen = defineModel({ type: Boolean, default: false })
// The region of the photo that has the tag, in pixels
const box = defineModel('box', { type: Object, default: null })

const { $carabassa, $notification } = useNuxtApp()
const { getTagValues, forgetTagValues } = useTagValues()

const form = ref(null)
const nameSelection = ref('') // An option of the list, or the text that the user writes
const type = ref('STRING')
const value = ref('')
const isCalendarOpen = ref(false)
const day = ref(null)
const knownValues = ref([])
const loadingValues = ref(false)
const saving = ref(false)

const nameOptions = computed(() => props.publicTagInfos.map(({ tagName, alias, description }) =>
  ({ title: alias || tagName, value: tagName, description })))

const name = computed(() => nameSelection.value?.value ?? nameSelection.value ?? '')
const tagInfo = computed(() =>
  props.publicTagInfos.find(({ tagName, alias }) => tagName === name.value || alias === name.value))
const fixedType = computed(() => tagInfo.value?.type)
const offersValues = computed(() => !!tagInfo.value && type.value === 'STRING')

const roundedBox = computed(() => box.value && {
  minX: Math.round(box.value.minX),
  minY: Math.round(box.value.minY),
  width: Math.round(box.value.width),
  height: Math.round(box.value.height)
})

const loadKnownValues = async () => {
  const tagName = tagInfo.value?.tagName
  knownValues.value = []
  loadingValues.value = offersValues.value
  if (!offersValues.value) return
  try {
    const values = await getTagValues(tagName)
    if (tagName === tagInfo.value?.tagName) knownValues.value = values
  } catch (err) {
    console.warn('Failed to load tag values:', err)
  } finally {
    if (tagName === tagInfo.value?.tagName) loadingValues.value = false
  }
}

// A tag that has a definition keeps its type
const selectName = (selection) => {
  nameSelection.value = selection
  if (fixedType.value) {
    nameSelection.value = nameOptions.value.find(option => option.value === tagInfo.value.tagName)
    type.value = ['LONG', 'DOUBLE'].includes(fixedType.value) ? 'NUMBER' : fixedType.value
  }
  loadKnownValues()
}

const selectDay = (date) => {
  if (date) {
    const month = String(date.getMonth() + 1).padStart(2, '0')
    value.value = `${date.getFullYear()}-${month}-${String(date.getDate()).padStart(2, '0')}`
  }
  isCalendarOpen.value = false
}

watch(type, (newType) => {
  value.value = newType === 'BOOLEAN' ? false : ''
  day.value = null
})

watch(() => props.publicTagInfos, ([first]) => selectName(name.value || first?.tagName), { immediate: true })

// A tag that was added or deleted is only in one of the two, and may have other values now
watch(() => props.item, (item, previousItem) => {
  const tags = [...(item.tags ?? []), ...(previousItem.tags ?? [])]
  const isInBoth = ({ id }) => tags.filter(tag => tag.id === id).length > 1
  tags.filter(tag => !isInBoth(tag)).forEach(({ name }) => forgetTagValues(name))
  loadKnownValues()
})

const close = () => {
  isOpen.value = false
  form.value?.reset()
  box.value = null
  type.value = 'STRING'
  value.value = ''
  selectName(props.publicTagInfos[0]?.tagName)
}

// For the server a number is LONG or DOUBLE
const getTypedValue = () => {
  if (type.value !== 'NUMBER') return { value: value.value, type: type.value }
  const number = Number(value.value)
  const isInteger = Number.isInteger(number) && !String(value.value).includes('.')
  return { value: number, type: fixedType.value ?? (isInteger ? 'LONG' : 'DOUBLE') }
}

const save = async () => {
  const { valid } = await form.value.validate()
  if (!valid) return

  saving.value = true
  try {
    const tag = {
      name: props.tagInfos.find(({ alias }) => alias === name.value)?.tagName ?? name.value,
      ...getTypedValue()
    }
    if (roundedBox.value) tag.boundingBox = roundedBox.value
    await $carabassa.addItemTag(props.item, tag)
    close()
    emit('added')
  } catch (err) {
    console.error('Error adding tag:', err)
    $notification.alert('Failed to add tag: ' + (err.message || 'Unknown error'))
  } finally {
    saving.value = false
  }
}
</script>
