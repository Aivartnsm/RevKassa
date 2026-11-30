<template>
  <PagePlaceholder title="Maksed" task="F15" />
  <!-- Organisation details (payee and IBAN) belong to payments: members pay to them -->
  <p class="organisation-link">
    <router-link :to="{ name: 'admin-organisation' }" class="btn btn-secondary">Ühingu andmed (saaja ja IBAN)</router-link>
  </p>
</template>

<script>
import PagePlaceholder from '@/components/common/PagePlaceholder.vue'

export default {
  name: 'AdminPaymentsView',
  components: { PagePlaceholder }
}
</script>

<style scoped>
.organisation-link {
  padding: 0 24px;
}

@media (max-width: 767px) {
  .organisation-link {
    padding: 0 16px;
  }
}
</style>
