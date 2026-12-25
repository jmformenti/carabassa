<template>
  <NuxtLayout>
    <NuxtPage />
  </NuxtLayout>
</template>

<style>
/* Global overlay blur for premium feel */
.v-overlay__scrim {
  backdrop-filter: blur(10px) !important;
  -webkit-backdrop-filter: blur(10px) !important;
  background-color: rgba(0, 0, 0, 0.65) !important;
  opacity: 1 !important;
}

/* Keep the content as wide as it was with Vuetify 3, which allowed wider containers */
@media (min-width: 960px) { .v-container:not(.v-container--fluid) { max-width: 900px; } }
@media (min-width: 1280px) { .v-container:not(.v-container--fluid) { max-width: 1200px; } }
@media (min-width: 1920px) { .v-container:not(.v-container--fluid) { max-width: 1800px; } }
@media (min-width: 2560px) { .v-container:not(.v-container--fluid) { max-width: 2400px; } }
</style>
