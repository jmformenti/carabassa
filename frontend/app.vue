<template>
  <NuxtLayout>
    <NuxtPage />
  </NuxtLayout>
</template>

<script setup>
import { useTheme } from 'vuetify'

const theme = useTheme()

useHead({
  titleTemplate: title => title ? `${title} · Carabassa` : 'Carabassa',
  // The bars of the phone have the colour of the page
  meta: [{ name: 'theme-color', content: () => theme.current.value.colors.background }]
})
</script>
