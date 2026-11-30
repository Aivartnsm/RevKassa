<template>
  <!-- Stands in for a view until its task builds it, so the routes and navigation can be used already -->
  <main class="page-placeholder">
    <h1>{{ title }}</h1>
    <p class="text-muted">See vaade lisandub taskis {{ task }}.</p>
  </main>
</template>

<script>
export default {
  name: 'PagePlaceholder',
  props: {
    title: {
      type: String,
      required: true
    },
    task: {
      type: String,
      required: true
    }
  }
}
</script>

<style scoped>
.page-placeholder {
  padding: 20px 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

@media (min-width: 1024px) {
  .page-placeholder {
    padding: 24px;
  }
}
</style>
