<template>
  <!-- A line icon drawn from SVG paths; takes the text colour -->
  <svg class="nav-icon" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
       stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <path v-for="path in paths" :key="path" :d="path"></path>
  </svg>
</template>

<script>
export default {
  name: 'NavIcon',
  props: {
    paths: { type: Array, required: true }
  }
}
</script>

<style scoped>
.nav-icon {
  flex: 0 0 auto;
}
</style>
