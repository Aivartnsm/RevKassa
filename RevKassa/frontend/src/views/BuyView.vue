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

      <!-- Not on a bar tablet: purchases there are always in the tablet's city -->
      <div v-if="cityOptions.length > 1" class="city-choice">
        <label for="buy-city">Linn</label>
        <select id="buy-city" class="input-compact" :value="cityId" :disabled="isLoading"
                @change="chooseCity(Number($event.target.value))">
          <option v-for="city in cityOptions" :key="city.cityId" :value="city.cityId">{{ city.name }}</option>
        </select>
        <span v-if="itemCount > 0" class="text-muted city-hint">Linna vahetus tühjendab tellimuse.</span>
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
import CityService from '@/api-services/CityService'
import FavouriteService from '@/api-services/FavouriteService'
import MeService from '@/api-services/MeService'
import ProductService from '@/api-services/ProductService'
import OrderPanel from '@/components/common/OrderPanel.vue'
import BottomBar from '@/components/common/BottomBar.vue'
import ShelfProduct from '@/components/common/ShelfProduct.vue'
import { addOne, basketItemCount, basketLines, basketTotalCents, clearBasket, getBasket, keepOnly, quantityOf } from '@/utils/basket'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro } from '@/utils/format'
import { getMemberCity, isOnTablet, memberBalanceCents, selectMemberCity, withMemberCity } from '@/utils/memberCity'
import { saveSession, SESSION_CHANGED_EVENT } from '@/utils/session'

const CITY_NOT_ACTIVE = 164

export default {
  name: 'BuyView',
  components: { BottomBar, OrderPanel, ShelfProduct },
  data() {
    return {
      products: [],
      favouriteIds: [],
      basket: getBasket(),
      balanceCents: 0,
      cities: [],
      cityId: null,
      isLoading: false,
      loadError: ''
    }
  },
  computed: {
    // The active cities, plus the member's own city if it has been deactivated meanwhile
    cityOptions() {
      if (this.cities.length === 0 || this.cities.some(city => city.cityId === this.cityId)) {
        return this.cities
      }
      const city = getMemberCity()
      return city ? [{ cityId: city.cityId, name: city.cityName }, ...this.cities] : this.cities
    },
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
        .catch(error => this.handleLoadError(error))
        .finally(() => this.isLoading = false)
    },
    // Only the city switch is missing without the list
    loadCities() {
      if (isOnTablet()) {
        return
      }
      CityService.getCities()
        .then(response => this.cities = response.data)
        .catch(() => this.cities = [])
    },
    // Another city sells other products. A new basket also gets a new requestId, so the server cannot take the next
    // purchase for a repeat of one tried in the city before.
    chooseCity(cityId) {
      selectMemberCity(this.cityOptions.find(city => city.cityId === cityId))
      clearBasket()
      this.basket = getBasket()
      this.products = []
      this.favouriteIds = []
      this.loadAll()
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
    // The picked city was deactivated meanwhile: back to the home city
    handleLoadError(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      if (errorCode === CITY_NOT_ACTIVE && withMemberCity().cityId) {
        selectMemberCity(null)
        this.loadAll()
        return
      }
      this.loadError = getErrorMessageFor(error)
    },
    refreshBalance() {
      const city = getMemberCity()
      this.cityId = city ? city.cityId : null
      this.balanceCents = memberBalanceCents()
    }
  },
  beforeMount() {
    this.refreshBalance()
    window.addEventListener(SESSION_CHANGED_EVENT, this.refreshBalance)
    this.loadCities()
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

.city-choice {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  font-weight: 600;
}

.city-choice .input-compact {
  flex: 0 1 240px;
  min-height: var(--touch-min);
}

.city-hint {
  font-size: 14px;
  font-weight: 400;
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

/* Products standing side by side, bottoms on one line per row */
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
