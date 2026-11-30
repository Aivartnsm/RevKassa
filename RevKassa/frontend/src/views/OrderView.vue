<template>
  <!-- Phone order step: lines with −/+, total, balance after and the confirm button in the bottom bar -->
  <main class="order-page">
    <router-link :to="{ name: 'buy' }" class="back-link">‹ Tagasi jookide juurde</router-link>
    <h1>Sinu tellimus</h1>

    <p v-if="isLoading && products.length === 0" class="text-muted" role="status">Laen…</p>
    <div v-else-if="loadError" class="alert-danger" role="alert">{{ loadError }}</div>
    <OrderPanel v-else :products="products" :basket="basket" :balance-cents="balanceCents" :is-reloading="isLoading"
                variant="page" @event-basket-changed="basket = $event" @event-products-outdated="loadProducts"
                @event-purchased="goToDone" />
  </main>
</template>

<script>
import ProductService from '@/api-services/ProductService'
import OrderPanel from '@/components/common/OrderPanel.vue'
import { getBasket, keepOnly } from '@/utils/basket'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { getSession, SESSION_CHANGED_EVENT } from '@/utils/session'

export default {
  name: 'OrderView',
  components: { OrderPanel },
  data() {
    return {
      products: [],
      basket: getBasket(),
      balanceCents: 0,
      isLoading: false,
      loadError: ''
    }
  },
  methods: {
    // Prices are loaded again here, so the total is never older than this page
    loadProducts() {
      this.isLoading = true
      ProductService.getProducts()
        .then(response => {
          this.products = response.data
          this.basket = keepOnly(response.data.map(product => product.id))
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    goToDone() {
      this.$router.push({ name: 'done' })
    },
    refreshBalance() {
      const session = getSession()
      this.balanceCents = session ? session.balanceCents : 0
    }
  },
  beforeMount() {
    this.refreshBalance()
    window.addEventListener(SESSION_CHANGED_EVENT, this.refreshBalance)
    this.loadProducts()
  },
  beforeUnmount() {
    window.removeEventListener(SESSION_CHANGED_EVENT, this.refreshBalance)
  }
}
</script>

<style scoped>
.order-page {
  max-width: 640px;
  margin: 0 auto;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.back-link {
  align-self: flex-start;
  min-height: var(--touch-min);
  display: inline-flex;
  align-items: center;
  text-decoration: none;
}

h1 {
  font-size: 30px;
}
</style>
