// The values that a tag has in the dataset, asked for only once
export const useTagValues = () => {
  const { $carabassa } = useNuxtApp()
  const valuesByTag = new Map()

  const getTagValues = (tagName) => {
    if (!valuesByTag.has(tagName)) {
      valuesByTag.set(tagName, $carabassa.getItemTagValues(tagName).catch((err) => {
        valuesByTag.delete(tagName)
        throw err
      }))
    }
    return valuesByTag.get(tagName)
  }

  const forgetTagValues = (tagName) => valuesByTag.delete(tagName)

  return { getTagValues, forgetTagValues }
}
