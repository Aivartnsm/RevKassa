<template>
  <!-- Placeholder until F04 (PIN pad) and F06 (password login) build this view. -->
  <main class="login-view">
    <BrandCrest size="medium" />
    <div class="card login-card">
      <h1>RevKassa</h1>
      <p class="text-muted">Sisselogimine lisandub järgmistes taskides.</p>
    </div>
  </main>
</template>

<script>
import BrandCrest from '@/components/common/BrandCrest.vue'

export default {
  name: 'LoginView',
  components: { BrandCrest }
}
</script>

<style scoped>
.login-view {
  max-width: 420px;
  margin: 0 auto;
  padding: 32px 20px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 24px;
}

.login-card {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
</style>
