<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Inventuur</h1>
      <router-link v-if="canViewProducts" :to="{ name: 'admin-products' }" class="btn btn-secondary">Tooted</router-link>
    </div>
    <p v-if="canEdit" class="text-muted">
      Loe üle, mis külmikus ja laos tegelikult on. Tühjaks jäetud rida jäetakse vahele. Erinevused salvestatakse
      parandustena.
    </p>

    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>
    <p v-if="isLoading" class="text-muted" role="status">Laen tooteid…</p>

    <template v-else-if="products.length > 0">
      <!-- The result as the server wrote it: its difference uses the stock at the moment of saving -->
      <section v-if="results.length > 0" class="form-success results" role="status" aria-label="Inventuuri tulemus">
        <strong>Inventuur salvestatud.</strong>
        <span v-if="changedResults.length === 0">Kõik loetud kogused klappisid.</span>
        <ul v-else class="result-list">
          <li v-for="result in changedResults" :key="result.productId">
            {{ result.name }}: {{ result.previousStockQty }} → {{ result.countedQty }}
            <span :class="result.difference < 0 ? 'text-debt' : 'text-prepaid'">({{ signed(result.difference) }})</span>
          </li>
        </ul>
      </section>

      <form class="stocktake-form" novalidate @submit.prevent="saveStocktake">
        <div class="table-card">
          <table class="data-table">
            <thead>
              <tr>
                <th>Toode</th>
                <th class="num">Süsteemis</th>
                <th v-if="canEdit">Loetud</th>
                <th v-if="canEdit" class="num">Vahe</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="product in products" :key="product.id">
                <td class="product-name">
                  {{ product.name }}<span v-if="!product.active" class="text-muted"> (peidetud)</span>
                </td>
                <td class="num">{{ product.stockQty }}</td>
                <td v-if="canEdit">
                  <input v-model="counted[product.id]" class="input-compact" inputmode="numeric" placeholder="—"
                         :aria-label="'Loetud: ' + product.name" :aria-invalid="invalidIds.includes(product.id)">
                </td>
                <td v-if="canEdit" class="num difference" :class="differenceClass(product)">{{ differenceText(product) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
        <div v-if="canEdit" class="form-footer">
          <span class="text-muted">{{ countedProductsText }}</span>
          <button type="submit" class="btn btn-primary" :disabled="isSaving">Salvesta inventuur</button>
        </div>
      </form>

      <section v-if="canEdit" class="write-off" aria-labelledby="write-off-title">
        <h2 id="write-off-title">Kanna maha</h2>
        <p class="text-muted">
          Katki läinud, aegunud või ära visatud kaup. Laoseis väheneb kohe ja põhjus jääb laoajalukku.
        </p>
        <p v-if="writeOffMessage" class="form-success" role="status">{{ writeOffMessage }}</p>
        <WriteOffForm :key="writeOffFormKey" :products="products" :is-saving="isWritingOff"
                      :error-message="writeOffError" @event-save="writeOff" />
      </section>
    </template>
  </main>
</template>

<script>
import AdminProductService from '@/api-services/AdminProductService'
import AdminStockService from '@/api-services/AdminStockService'
import WriteOffForm from '@/components/forms/WriteOffForm.vue'
import { canEdit, canView } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { parseWholeNumberInput } from '@/utils/format'

const MAX_COUNT = 100000

export default {
  name: 'AdminStocktakeView',
  components: { WriteOffForm },
  data() {
    return {
      canEdit: canEdit('STOCKTAKE'),
      canViewProducts: canView('PRODUCTS'),
      products: [],
      // productId → counted quantity as typed ('' = not counted)
      counted: {},
      isLoading: false,
      loadError: '',
      isSaving: false,
      errorMessage: '',
      invalidIds: [],
      results: [],
      isWritingOff: false,
      writeOffError: '',
      writeOffMessage: '',
      writeOffFormKey: 0
    }
  },
  computed: {
    countedProducts() {
      return this.products.filter(product => this.countOf(product) !== null)
    },
    countedProductsText() {
      return this.countedProducts.length + ' / ' + this.products.length + ' toodet loetud'
    },
    changedResults() {
      return this.results.filter(result => result.difference !== 0)
    }
  },
  methods: {
    loadProducts() {
      this.isLoading = true
      AdminProductService.getProducts()
        .then(response => this.setProducts(response.data))
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    saveStocktake() {
      this.results = []
      this.errorMessage = this.findProblem()
      if (this.errorMessage !== '') {
        return
      }
      this.isSaving = true
      const lines = this.countedProducts.map(product => ({ productId: product.id, countedQty: this.countOf(product) }))
      AdminStockService.recordStocktake({ lines: lines, note: null })
        .then(response => this.handleStocktakeSaved(response.data))
        .catch(error => this.errorMessage = this.messageFor(error))
        .finally(() => this.isSaving = false)
    },
    writeOff(writeOffLine) {
      this.isWritingOff = true
      this.writeOffError = ''
      this.writeOffMessage = ''
      const request = { lines: [{ productId: writeOffLine.productId, quantity: writeOffLine.quantity }], note: writeOffLine.note }
      AdminStockService.recordWriteOff(request)
        .then(response => this.handleWrittenOff(response.data, writeOffLine.quantity))
        .catch(error => this.writeOffError = this.messageFor(error))
        .finally(() => this.isWritingOff = false)
    },
    differenceText(product) {
      const count = this.countOf(product)
      return count === null ? '' : this.signed(count - product.stockQty)
    },
    differenceClass(product) {
      const count = this.countOf(product)
      if (count === null || count === product.stockQty) {
        return 'text-muted'
      }
      return count < product.stockQty ? 'text-debt' : 'text-prepaid'
    },
    signed(number) {
      if (number > 0) {
        return '+' + number
      }
      return number < 0 ? '−' + Math.abs(number) : '0'
    },
    // null while the field is empty or not a valid count
    countOf(product) {
      const count = parseWholeNumberInput(this.counted[product.id])
      return count === null || count > MAX_COUNT ? null : count
    },
    setProducts(products) {
      this.products = [...products.filter(product => product.active), ...products.filter(product => !product.active)]
      this.counted = Object.fromEntries(products.map(product => [product.id, '']))
    },
    findProblem() {
      this.invalidIds = this.products
        .filter(product => this.counted[product.id].trim() !== '' && this.countOf(product) === null)
        .map(product => product.id)
      if (this.invalidIds.length > 0) {
        return 'Kontrolli märgitud ridu: loetud kogus on täisarv 0 või rohkem.'
      }
      return this.countedProducts.length === 0 ? 'Sisesta vähemalt ühe toote loetud kogus.' : ''
    },
    handleStocktakeSaved(results) {
      this.results = results
      for (const result of results) {
        this.updateStock(result.productId, result.countedQty)
        this.counted[result.productId] = ''
      }
    },
    handleWrittenOff(stockAfter, quantity) {
      const line = stockAfter[0]
      this.updateStock(line.productId, line.stockQty)
      this.writeOffMessage = line.name + ': maha kantud ' + quantity + ' tk, laos nüüd ' + line.stockQty + ' tk.'
      this.writeOffFormKey++
    },
    updateStock(productId, stockQty) {
      this.products.find(product => product.id === productId).stockQty = stockQty
    },
    messageFor(error) {
      if (!error.response) {
        return getErrorMessageFor(error)
      }
      return getErrorMessage((error.response.data || {}).errorCode)
    }
  },
  beforeMount() {
    this.loadProducts()
  }
}
</script>

<style scoped>
.data-table {
  min-width: 560px;
}

.product-name {
  font-weight: 600;
}

.difference {
  font-weight: 700;
}

.stocktake-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
  gap: 14px;
}

.results {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.result-list {
  margin: 0;
  padding-left: 20px;
}

.write-off {
  margin-top: 8px;
  padding: 18px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  border-radius: 14px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
}

@media (max-width: 767px) {
  .form-footer .btn {
    flex: 1 1 100%;
  }
}
</style>
