export const isVideo = (item) => {
  return item && item.type && item.type.toLowerCase() === 'video'
}

export const formatSize = (bytes) => {
  if (bytes === 0) return '0 Bytes'
  const k = 1024
  const sizes = ['Bytes', 'KB', 'MB', 'GB', 'TB']
  const i = Math.floor(Math.log(bytes) / Math.log(k))
  return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i]
}

export const formatDate = (dateString, options = {
  weekday: 'long',
  year: 'numeric',
  month: 'long',
  day: 'numeric'
}) => {
  if (!dateString) return ''
  return new Date(dateString).toLocaleDateString(undefined, options)
}

const MONTH = 30 * 24 * 60 * 60 * 1000

// The heading of a day in a list, which has to be short: with the day of the week when it is of
// the last months, and with the year when it is older
export const formatDay = (date) => {
  if (!date) return 'No date'
  const isRecent = Math.abs(new Date() - new Date(date)) < 11 * MONTH
  return formatDate(date, { day: 'numeric', month: 'short', ...(isRecent ? { weekday: 'short' } : { year: 'numeric' }) })
}

// Puts together the items of the same day of a list that is ordered by that date
export const groupByDay = (items, dateField) => {
  const days = []
  for (const item of items) {
    const date = item[dateField]
    const day = date ? new Date(date).toDateString() : null
    if (days.length === 0 || days.at(-1).day !== day) days.push({ key: item.id, day, date, items: [] })
    days.at(-1).items.push(item)
  }
  return days
}

// The page with the list of a dataset, and the one with all the information of an item
export const getDatasetPath = (name) => `/dataset/${encodeURIComponent(name)}`
export const getItemPath = ({ datasetName, id }) => `${getDatasetPath(datasetName)}/item/${id}`

export const parseTagValue = (val) => {
  if (val === null || val === undefined) return ''
  if (typeof val === 'boolean') return val.toString()
  if (typeof val === 'number') {
    // Only treat as date if it's a very large number (likely epoch ms > year 2000)
    if (val > 946684800000) {
      const d = new Date(val)
      const iso = d.toISOString()
      return iso.endsWith('T00:00:00.000Z') || iso.endsWith('T00:00:00Z') ? iso.split('T')[0] : d.toLocaleString()
    }
    return val.toString()
  }

  const strVal = String(val)
  // Check for YYYY-MM-DD or ISO pattern
  const isDateString = /^\d{4}-\d{2}-\d{2}/.test(strVal)

  if (isDateString) {
    const d = new Date(strVal)
    if (!isNaN(d.getTime())) {
      const iso = d.toISOString()
      if (iso.endsWith('T00:00:00.000Z') || iso.endsWith('T00:00:00Z') || strVal.includes('T00:00:00')) {
        return iso.split('T')[0]
      }
      return d.toLocaleString()
    }
  }
  return strVal
}

const ISO_TIMESTAMP = /^(\d{4}-\d{2}-\d{2})T\d{2}:\d{2}(:\d{2}(\.\d+)?)?(Z|[+-]\d{2}:?\d{2})?$/
const NEEDS_QUOTES = /[\s:<>="]/

// Writes a name or a value of a search in the syntax the backend understands: inside quotes,
// \" is a quote and \\ a backslash.
export const quoteIfNeeded = (text) => NEEDS_QUOTES.test(text) ? `"${text.replace(/["\\]/g, '\\$&')}"` : text

// Builds the search of the items that have a tag, in the syntax the backend understands.
export const buildTagSearch = (name, value) => {
  const searchName = quoteIfNeeded(String(name))
  if (value === null || value === undefined || value === '') return searchName

  const text = String(value)
  const timestamp = text.match(ISO_TIMESTAMP)
  const searchValue = timestamp ? timestamp[1] : quoteIfNeeded(text)
  return `${searchName}:${searchValue}`
}
