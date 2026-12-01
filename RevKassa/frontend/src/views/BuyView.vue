<template>
  <div class="buy-layout">
    <main class="buy-main">
      <div class="buy-header">
        <h1>Mida sa võtad?</h1>
        <router-link :to="{ name: 'customise' }" class="btn btn-secondary customise-link">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
               stroke-linejoin="round" aria-hidden="true">
            <path d="M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1-4.4-4.3 6.1-.9z"></path>
          </svg>
          Kohanda
        </router-link>
      </div>

      <p v-if="isLoading && products.length === 0" class="text-muted" role="status">Laen jooke…</p>
      <div v-else-if="loadError" class="alert-danger load-error" role="alert">
        <span>{{ loadError }}</span>
        <button type="button" class="btn btn-secondary" @click="loadAll">Proovi uuesti</button>
      </div>

      <template v-else>
        <template v-if="favouriteProducts.length > 0">
          <h2 class="section-title section-title--favourites">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
              <path d="M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1-4.4-4.3 6.1-.9z"></path>
            </svg>
            Sinu lemmikud
          </h2>
          <div class="shelf">
            <ShelfProduct v-for="product in favouriteProducts" :key="product.id" :product="product"
                         :quantity="quantityOf(product)" @event-add="addToBasket" />
          </div>
        </template>
        <router-link v-else :to="{ name: 'customise' }" class="favourites-hint">
          Vajuta <b>Kohanda</b> ja märgi oma tavalised joogid tärniga. Need on siin esimesena.
        </router-link>

        <h2 class="section-title">{{ favouriteProducts.length > 0 ? 'Kõik muu' : 'Kõik joogid' }}</h2>
        <div class="shelf">
          <ShelfProduct v-for="product in otherProducts" :key="product.id" :product="product"
                       :quantity="quantityOf(product)" @event-add="addToBasket" />
        </div>
      </template>

      <!-- Phone: to the order step. The tablet has the order panel instead. -->
      <div v-if="itemCount > 0" class="phone-only">
        <BottomBar>
          <router-link :to="{ name: 'order' }" class="btn btn-primary order-link">
            <span>Vaata tellimust · {{ itemCount }} tk</span>
            <span>{{ formatEuro(totalCents) }}</span>
          </router-link>
        </BottomBar>
      </div>
    </main>

    <aside class="buy-panel">
      <OrderPanel :products="products" :basket="basket" :balance-cents="balanceCents" :is-reloading="isLoading"
                  variant="panel" @event-basket-changed="basket = $event" @event-products-outdated="loadProducts"
                  @event-purchased="goToDone" />
    </aside>
  </div>
</template>

<script>
import FavouriteService from '@/api-services/FavouriteService'
import MeService from '@/api-services/MeService'
import ProductService from '@/api-services/ProductService'
import OrderPanel from '@/components/common/OrderPanel.vue'
import BottomBar from '@/components/common/BottomBar.vue'
import ShelfProduct from '@/components/common/ShelfProduct.vue'
import { addOne, basketItemCount, basketLines, basketTotalCents, getBasket, keepOnly, quantityOf } from '@/utils/basket'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro } from '@/utils/format'
import { getSession, saveSession, SESSION_CHANGED_EVENT } from '@/utils/session'

export default {
  name: 'BuyView',
  components: { BottomBar, OrderPanel, ShelfProduct },
  data() {
    return {
      products: [],
      favouriteIds: [],
      basket: getBasket(),
      balanceCents: 0,
      isLoading: false,
      loadError: ''
    }
  },
  computed: {
    favouriteProducts() {
      return this.favouriteIds
        .map(productId => this.products.find(product => product.id === productId))
        .filter(product => product)
    },
    otherProducts() {
      return this.products.filter(product => !this.favouriteIds.includes(product.id))
    },
    lines() {
      return basketLines(this.basket, this.products)
    },
    itemCount() {
      return basketItemCount(this.lines)
    },
    totalCents() {
      return basketTotalCents(this.lines)
    }
  },
  methods: {
    // Products, favourites and a fresh balance together; the products alone after a price change
    loadAll() {
      this.isLoading = true
      this.loadError = ''
      Promise.all([ProductService.getProducts(), FavouriteService.getFavourites(), MeService.getMe()])
        .then(([products, favourites, me]) => {
          this.setProducts(products.data)
          this.favouriteIds = favourites.data.productIds
          saveSession(me.data)
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    loadProducts() {
      this.isLoading = true
      ProductService.getProducts()
        .then(response => this.setProducts(response.data))
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    addToBasket(product) {
      this.basket = addOne(product.id)
    },
    quantityOf(product) {
      return quantityOf(this.basket, product.id)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    goToDone() {
      this.$router.push({ name: 'done' })
    },
    // A product hidden meanwhile cannot be bought: it leaves the basket
    setProducts(products) {
      this.products = products
      this.basket = keepOnly(products.map(product => product.id))
    },
    refreshBalance() {
      const session = getSession()
      this.balanceCents = session ? session.balanceCents : 0
    }
  },
  beforeMount() {
    this.refreshBalance()
    window.addEventListener(SESSION_CHANGED_EVENT, this.refreshBalance)
    this.loadAll()
  },
  beforeUnmount() {
    window.removeEventListener(SESSION_CHANGED_EVENT, this.refreshBalance)
  }
}
</script>

<style scoped>
/* Phone first: one column, two tiles per row */
.buy-main {
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.buy-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}

.customise-link {
  min-height: 40px;
  padding: 0 12px;
  font-size: 14px;
}

.section-title {
  margin-top: 6px;
  font-family: var(--font-body);
  font-size: 17px;
  color: var(--color-text-muted);
}

.section-title--favourites {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--color-accent);
}

/* Products standing side by side: no gap, so their shelf boards join into one shelf per row */
.shelf {
  --shelf-scale: 0.72;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 6px 0;
}

.favourites-hint {
  padding: 14px 16px;
  border-radius: 14px;
  border: 1px dashed var(--color-accent);
  color: var(--color-text);
  font-weight: 400;
  text-decoration: none;
}

.order-link {
  width: 100%;
  justify-content: space-between;
  padding: 0 18px;
}

.load-error {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.buy-panel {
  display: none;
}

/* Bar tablet: four tiles per row and the order panel always visible on the right */
@media (min-width: 1024px) {
  .buy-layout {
    display: flex;
    align-items: flex-start;
  }

  .buy-main {
    flex: 1 1 auto;
    min-width: 0;
    padding: 20px 24px;
    gap: 14px;
  }

  .buy-header h1 {
    font-size: 36px;
  }

  .customise-link {
    min-height: 48px;
    padding: 0 16px;
    font-size: 17px;
  }

  .section-title {
    font-size: 19px;
  }

  .shelf {
    --shelf-scale: 1;
    grid-template-columns: repeat(5, minmax(0, 1fr));
    gap: 10px 0;
  }

  .phone-only {
    display: none;
  }

  .buy-panel {
    position: sticky;
    top: 76px;
    flex: 0 0 400px;
    height: calc(100dvh - 76px);
    display: block;
    border-left: 1px solid var(--color-line);
    background: #111614;
  }
}
</style>
