<template>
  <ItemCollection 
    key="favorites-page"
    title="Favorites"
    :allow-search="false"
    :allow-upload="false"
    :favorites="true"
  />
</template>

<script setup>
import ItemCollection from '~/components/ItemCollection.vue'

useHead({ title: 'Favorites' })
</script>
