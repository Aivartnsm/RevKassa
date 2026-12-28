<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Registreeri tarne</h1>
      <router-link v-if="canViewProducts" :to="{ name: 'admin-products' }" class="btn btn-secondary">Tooted</router-link>
    </div>
    <p v-if="canEdit" class="text-muted">
      Sisesta saabunud kogus tükkides (kast 20 = 20). Ühiku hind on valikuline ja läheb ainult marginaali aruandesse.
    </p>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>
    <p v-if="isLoading" class="text-muted" role="status">Laen tooteid…</p>

    <form v-else-if="products.length > 0" class="delivery-form" novalidate @submit.prevent="saveDelivery">
      <div class="table-card">
        <table class="data-table">
          <thead>
            <tr>
              <th>Toode</th>
              <th class="num">Laos praegu</th>
              <th v-if="canEdit">Saabus (tk)</th>
              <th v-if="canEdit">Ühiku hind (€)</th>
              <th v-if="canEdit" class="num">Pärast</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="product in products" :key="product.id" :class="{ 'row-hidden': !product.active }">
              <td class="product-name">
                {{ product.name }}<span v-if="!product.active" class="text-muted"> (peidetud)</span>
              </td>
              <td class="num">{{ product.stockQty }}</td>
              <td v-if="canEdit">
                <input v-model="entries[product.id].quantity" class="input-compact" inputmode="numeric" placeholder="0"
                       :aria-label="'Saabus: ' + product.name" :aria-invalid="invalidIds.includes(product.id)">
              </td>
              <td v-if="canEdit">
                <input v-model="entries[product.id].unitCost" class="input-compact input-cost" inputmode="decimal"
                       placeholder="valikuline" :aria-label="'Ühiku hind: ' + product.name"
                       :aria-invalid="invalidIds.includes(product.id)">
              </td>
              <td v-if="canEdit" class="num stock-after" :class="{ 'stock-after--changed': quantityOf(product) > 0 }">
                {{ product.stockQty + quantityOf(product) }}
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <label v-if="canEdit" class="field note-field">
        Märkus (valikuline)
        <input v-model.trim="note" class="input-compact" maxlength="500" placeholder="nt tarnija, arve number">
      </label>
      <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
      <div v-if="canEdit" class="delivery-footer">
        <span class="units">{{ totalUnits }} tk selles tarnes</span>
        <button type="submit" class="btn btn-primary" :disabled="isSaving">Salvesta tarne</button>
      </div>
    </form>
  </main>
</template>

<script>
import AdminProductService from '@/api-services/AdminProductService'
import AdminStockService from '@/api-services/AdminStockService'
import { canEdit, canView } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { parseEuroInput, parseWholeNumberInput } from '@/utils/format'

const MAX_QUANTITY = 10000
const MAX_UNIT_COST_CENTS = 1000000

export default {
  name: 'AdminDeliveryView',
  data() {
    return {
      canEdit: canEdit('DELIVERY'),
      canViewProducts: canView('PRODUCTS'),
      products: [],
      // productId → { quantity, unitCost } as typed
      entries: {},
      note: '',
      isLoading: false,
      loadError: '',
      isSaving: false,
      errorMessage: '',
      invalidIds: [],
      successMessage: ''
    }
  },
  computed: {
    totalUnits() {
      return this.products.reduce((sum, product) => sum + this.quantityOf(product), 0)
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
    saveDelivery() {
      this.successMessage = ''
      this.errorMessage = this.findProblem()
      if (this.errorMessage !== '') {
        return
      }
      this.isSaving = true
      AdminStockService.recordDelivery({ lines: this.deliveryLines(), note: this.note === '' ? null : this.note })
        .then(response => this.handleSaved(response.data))
        .catch(error => this.errorMessage = this.messageFor(error))
        .finally(() => this.isSaving = false)
    },
    // A valid quantity for the "Pärast" column and the total; anything not yet valid counts as 0
    quantityOf(product) {
      const quantity = parseWholeNumberInput(this.entries[product.id].quantity)
      return quantity === null ? 0 : quantity
    },
    setProducts(products) {
      // Shown products first: hidden ones can still be delivered, but rarely are
      this.products = [...products.filter(product => product.active), ...products.filter(product => !product.active)]
      this.entries = Object.fromEntries(products.map(product => [product.id, { quantity: '', unitCost: '' }]))
    },
    findProblem() {
      this.invalidIds = this.products.filter(product => !this.isRowValid(this.entries[product.id])).map(product => product.id)
      if (this.invalidIds.length > 0) {
        return 'Kontrolli märgitud ridu: kogus on täisarv 1–10 000, ühiku hind eurodes (nt 1,20) ja ainult koos kogusega.'
      }
      return this.totalUnits === 0 ? 'Sisesta vähemalt ühe toote kogus.' : ''
    },
    // An empty row is fine (skipped); a row with a price needs a quantity
    isRowValid(entry) {
      const quantityText = entry.quantity.trim()
      const costText = entry.unitCost.trim()
      if (quantityText === '' || quantityText === '0') {
        return costText === ''
      }
      const quantity = parseWholeNumberInput(quantityText)
      if (quantity === null || quantity > MAX_QUANTITY) {
        return false
      }
      const unitCostCents = parseEuroInput(costText)
      return costText === '' || (unitCostCents !== null && unitCostCents <= MAX_UNIT_COST_CENTS)
    },
    deliveryLines() {
      return this.products
        .filter(product => this.quantityOf(product) > 0)
        .map(product => {
          const costText = this.entries[product.id].unitCost.trim()
          return {
            productId: product.id,
            quantity: this.quantityOf(product),
            unitCostCents: costText === '' ? null : parseEuroInput(costText)
          }
        })
    },
    handleSaved(stockAfter) {
      const units = this.totalUnits
      for (const line of stockAfter) {
        const product = this.products.find(candidate => candidate.id === line.productId)
        product.stockQty = line.stockQty
        this.entries[line.productId] = { quantity: '', unitCost: '' }
      }
      this.note = ''
      this.successMessage = 'Tarne salvestatud: ' + units + ' tk, ' + stockAfter.length + ' toodet. Laoseis on uuendatud.'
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
  min-width: 640px;
}

.product-name {
  font-weight: 600;
}

.row-hidden .product-name {
  font-weight: 400;
}

.input-cost {
  width: 130px;
}

.stock-after {
  color: var(--color-text-muted);
}

.stock-after--changed {
  color: var(--color-accent);
  font-weight: 700;
}

.delivery-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.note-field {
  max-width: 480px;
}

.note-field .input-compact {
  width: 100%;
}

.delivery-footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
  gap: 14px;
}

.units {
  font-weight: 600;
}

@media (max-width: 767px) {
  .delivery-footer .btn {
    flex: 1 1 100%;
  }
}
</style>
