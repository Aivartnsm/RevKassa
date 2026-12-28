<template>
  <main class="customise-page">
    <div class="customise-header">
      <div>
        <h1>Kohanda ostuvaadet</h1>
        <p class="text-muted">Märgi tärniga joogid, mida tavaliselt võtad. Need on ostuvaates esimesena, selles järjekorras.<template v-if="cityLabel"> Igal linnal on oma lemmikud, praegu: {{ cityLabel }}.</template></p>
      </div>
      <button type="button" class="btn btn-primary tablet-only" :disabled="isSaving || isLoading" @click="save">Valmis</button>
    </div>

    <p v-if="isLoading" class="text-muted" role="status">Laen jooke…</p>
    <p v-else-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <template v-else>
      <h2>Lemmikud</h2>
      <p v-if="favouriteProducts.length === 0" class="text-muted">Lemmikuid veel pole. Märgi allpool midagi tärniga.</p>
      <ol class="drink-list">
        <li v-for="(product, index) in favouriteProducts" :key="product.id" class="drink-row">
          <div class="drink-text">
            <div class="drink-name">{{ product.name }}</div>
            <div class="text-muted drink-meta">{{ metaOf(product) }}</div>
          </div>
          <button type="button" class="icon-button" :disabled="index === 0" :aria-label="'Liiguta üles: ' + product.name"
                  @click="move(index, -1)">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4"
                 stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 15l6-6 6 6"></path></svg>
          </button>
          <button type="button" class="icon-button" :disabled="index === favouriteProducts.length - 1"
                  :aria-label="'Liiguta alla: ' + product.name" @click="move(index, 1)">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4"
                 stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 9l6 6 6-6"></path></svg>
          </button>
          <button type="button" class="icon-button star star--on" aria-pressed="true"
                  :aria-label="'Eemalda lemmikutest: ' + product.name" @click="toggleFavourite(product)">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="currentColor" stroke="currentColor" stroke-width="2"
                 stroke-linejoin="round" aria-hidden="true"><path :d="starPath"></path></svg>
          </button>
        </li>
      </ol>

      <h2>Muud joogid</h2>
      <ul class="drink-list">
        <li v-for="product in otherProducts" :key="product.id" class="drink-row">
          <div class="drink-text">
            <div class="drink-name">{{ product.name }}</div>
            <div class="text-muted drink-meta">{{ metaOf(product) }}</div>
          </div>
          <button type="button" class="icon-button star" aria-pressed="false"
                  :aria-label="'Lisa lemmikutesse: ' + product.name" @click="toggleFavourite(product)">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
                 stroke-linejoin="round" aria-hidden="true"><path :d="starPath"></path></svg>
          </button>
        </li>
      </ul>
      <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
    </template>

    <div class="phone-only">
      <BottomBar>
        <button type="button" class="btn btn-primary done-button" :disabled="isSaving || isLoading" @click="save">Valmis</button>
      </BottomBar>
    </div>
  </main>
</template>

<script>
import FavouriteService from '@/api-services/FavouriteService'
import ProductService from '@/api-services/ProductService'
import BottomBar from '@/components/common/BottomBar.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { memberCityLabel } from '@/utils/memberCity'

export default {
  name: 'CustomiseView',
  components: { BottomBar },
  data() {
    return {
      cityLabel: memberCityLabel(),
      products: [],
      // In the member's order; may hold hidden products, which are kept but not shown
      favouriteIds: [],
      isLoading: false,
      loadError: '',
      isSaving: false,
      errorMessage: '',
      starPath: 'M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1-4.4-4.3 6.1-.9z'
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
    }
  },
  methods: {
    load() {
      this.isLoading = true
      Promise.all([ProductService.getProducts(), FavouriteService.getFavourites()])
        .then(([products, favourites]) => {
          this.products = products.data
          this.favouriteIds = favourites.data.productIds
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    toggleFavourite(product) {
      this.favouriteIds = this.favouriteIds.includes(product.id)
        ? this.favouriteIds.filter(productId => productId !== product.id)
        : [...this.favouriteIds, product.id]
    },
    // index and direction are within the shown favourites; hidden ones keep their place in the saved list
    move(index, direction) {
      const shownIds = this.favouriteProducts.map(product => product.id)
      const first = this.favouriteIds.indexOf(shownIds[index])
      const second = this.favouriteIds.indexOf(shownIds[index + direction])
      const ids = [...this.favouriteIds]
      ;[ids[first], ids[second]] = [ids[second], ids[first]]
      this.favouriteIds = ids
    },
    save() {
      this.isSaving = true
      this.errorMessage = ''
      FavouriteService.replaceFavourites(this.favouriteIds)
        .then(() => this.$router.push({ name: 'buy' }))
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isSaving = false)
    },
    metaOf(product) {
      return [product.style, product.volumeMl ? product.volumeMl + ' ml' : null].filter(part => part).join(' · ')
    }
  },
  beforeMount() {
    this.load()
  }
}
</script>

<style scoped>
.customise-page {
  max-width: 760px;
  margin: 0 auto;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.customise-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}

.customise-header h1 {
  font-size: 30px;
}

h2 {
  margin-top: 6px;
  font-family: var(--font-body);
  font-size: 17px;
  color: var(--color-text-muted);
}

.drink-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.drink-row {
  padding: 8px 8px 8px 14px;
  display: flex;
  align-items: center;
  gap: 6px;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
}

.drink-text {
  flex: 1 1 auto;
  min-width: 0;
}

.drink-name {
  font-weight: 600;
}

.drink-meta {
  font-size: 14px;
}

.icon-button {
  flex: 0 0 auto;
  width: 48px;
  height: 48px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 12px;
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text);
}

.icon-button:disabled {
  opacity: 0.3;
}

.star {
  color: var(--color-text-muted);
}

.star--on {
  border-color: var(--color-accent);
  color: var(--color-accent);
}

.done-button {
  width: 100%;
}

.tablet-only {
  display: none;
}

@media (min-width: 1024px) {
  .customise-page {
    padding: 20px 24px;
  }

  .customise-header h1 {
    font-size: 36px;
  }

  .tablet-only {
    display: inline-flex;
    flex: 0 0 auto;
    padding: 0 32px;
  }

  .phone-only {
    display: none;
  }
}
</style>
