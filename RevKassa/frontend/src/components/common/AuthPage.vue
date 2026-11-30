<template>
  <!-- Frame of the pages before login (password link, forgot password): coat of arms and one centred column -->
  <main class="auth-page">
    <div class="auth-column">
      <BrandCrest size="small" />
      <slot></slot>
    </div>
  </main>
</template>

<script>
import BrandCrest from '@/components/common/BrandCrest.vue'

export default {
  name: 'AuthPage',
  components: { BrandCrest }
}
</script>

<style scoped>
.auth-page {
  min-height: 100dvh;
  padding: 24px 28px;
  display: flex;
  justify-content: center;
  align-items: center;
}

.auth-column {
  width: 100%;
  max-width: 400px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.auth-column > :first-child {
  align-self: center;
}
</style>
