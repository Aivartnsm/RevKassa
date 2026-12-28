<template>
  <main class="admin-page product-page">
    <router-link :to="{ name: 'admin-products' }" class="back-link">‹ Laoseis</router-link>

    <p v-if="isLoading" class="text-muted" role="status">Laen toodet…</p>
    <p v-else-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <template v-else-if="product">
      <div>
        <h1>{{ product.name }}</h1>
        <p class="text-muted">{{ metaText }}</p>
      </div>

      <div class="stock-card">
        <span class="text-muted">Laos</span>
        <span class="stock-card-value">
          <span class="stock-number">{{ product.stockQty }}</span>
          <StatusPill v-bind="status" />
        </span>
      </div>
      <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
      <div v-if="isConflict" class="alert-danger conflict" role="alert">
        <span>Keegi muutis seda toodet vahepeal.</span>
        <button type="button" class="btn btn-secondary" @click="loadProduct">Laadi uuesti</button>
      </div>

      <!-- F08: quick delivery with the usual pack sizes -->
      <section v-if="canDeliver" class="card section" aria-labelledby="delivery-title">
        <h2 id="delivery-title">Saabunud tarne</h2>
        <div class="stepper">
          <button type="button" class="stepper-button" aria-label="Vähem" :disabled="deliveryQuantity === 0"
                  @click="changeDelivery(-1)">−</button>
          <span class="stepper-value" aria-live="polite">{{ deliveryQuantity }}</span>
          <button type="button" class="stepper-button" aria-label="Rohkem" @click="changeDelivery(1)">+</button>
        </div>
        <div class="quick-buttons">
          <button v-for="pack in packSizes" :key="pack.quantity" type="button" class="btn btn-secondary"
                  @click="changeDelivery(pack.quantity)">{{ pack.label }}</button>
        </div>
        <label class="field">
          Ühiku hind (€, valikuline)
          <input v-model="deliveryUnitCost" class="input" inputmode="decimal" placeholder="marginaali aruandeks"
                 :aria-invalid="deliveryError !== ''">
        </label>
        <p v-if="deliveryQuantity > 0" class="text-muted">Pärast tarnet laos {{ product.stockQty + deliveryQuantity }} tk.</p>
        <p v-if="deliveryError" class="form-error" role="alert">{{ deliveryError }}</p>
        <button type="button" class="btn btn-primary" :disabled="isSavingDelivery || deliveryQuantity === 0"
                @click="saveDelivery">Salvesta tarne</button>
      </section>

      <!-- F09: count this product -->
      <section v-if="canCount" class="card section" aria-labelledby="count-title">
        <h2 id="count-title">Inventuur</h2>
        <label class="field">
          Loetud praegu
          <input v-model="countedText" class="input" inputmode="numeric" :placeholder="String(product.stockQty)"
                 :aria-invalid="countError !== ''">
        </label>
        <p class="text-muted">{{ countDifferenceText }}</p>
        <p v-if="countError" class="form-error" role="alert">{{ countError }}</p>
        <button type="button" class="btn btn-primary" :disabled="isSavingCount" @click="saveCount">Salvesta loendus</button>
      </section>

      <section v-if="canCount" class="card section" aria-labelledby="write-off-title">
        <h2 id="write-off-title">Kanna maha</h2>
        <p class="text-muted">Katki läinud, aegunud või ära visatud.</p>
        <WriteOffForm :key="writeOffFormKey" :products="[product]" :is-saving="isWritingOff" :error-message="writeOffError"
                      @event-save="writeOff" />
      </section>

      <section v-if="canEdit" class="card section" aria-labelledby="image-title">
        <h2 id="image-title">Pilt</h2>
        <ProductImageForm :product="product" @event-image-changed="product.imageVersion = $event.imageVersion" />
      </section>

      <section v-if="canEdit" class="card section" aria-labelledby="edit-title">
        <h2 id="edit-title">Muuda toodet</h2>
        <ProductForm :product="product" :can-cancel="false" save-label="Salvesta muudatused" :is-saving="isSavingProduct"
                     :error-message="productError" @event-save="saveProduct" />
      </section>

      <button v-if="canEdit" type="button" class="btn btn-secondary" :disabled="isSavingProduct" @click="toggleVisibility">
        {{ product.active ? 'Peida ostuvaatest' : 'Näita ostuvaates' }}
      </button>
    </template>
  </main>
</template>

<script>
import AdminProductService from '@/api-services/AdminProductService'
import AdminStockService from '@/api-services/AdminStockService'
import StatusPill from '@/components/common/StatusPill.vue'
import ProductForm from '@/components/forms/ProductForm.vue'
import ProductImageForm from '@/components/forms/ProductImageForm.vue'
import WriteOffForm from '@/components/forms/WriteOffForm.vue'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro, parseEuroInput, parseWholeNumberInput } from '@/utils/format'
import { productStatus, toProductUpdateRequest } from '@/utils/products'

const HTTP_CONFLICT = 409
const MAX_QUANTITY = 10000
const MAX_UNIT_COST_CENTS = 1000000

export default {
  name: 'AdminProductView',
  components: { ProductForm, ProductImageForm, StatusPill, WriteOffForm },
  data() {
    return {
      // Delivery and counting are pages of their own among the rights
      canEdit: canEdit('PRODUCTS'),
      canDeliver: canEdit('DELIVERY'),
      canCount: canEdit('STOCKTAKE'),
      product: null,
      isLoading: false,
      loadError: '',
      successMessage: '',
      isConflict: false,
      packSizes: [
        { quantity: 6, label: '+6' },
        { quantity: 20, label: '+20 kast' },
        { quantity: 24, label: '+24 pakk' }
      ],
      deliveryQuantity: 0,
      deliveryUnitCost: '',
      isSavingDelivery: false,
      deliveryError: '',
      countedText: '',
      isSavingCount: false,
      countError: '',
      isWritingOff: false,
      writeOffError: '',
      writeOffFormKey: 0,
      isSavingProduct: false,
      productError: ''
    }
  },
  computed: {
    productId() {
      return Number(this.$route.params.id)
    },
    status() {
      return productStatus(this.product)
    },
    metaText() {
      const parts = [this.product.style, this.product.volumeMl ? this.product.volumeMl + ' ml' : null, formatEuro(this.product.priceCents)]
      return parts.filter(part => part).join(' · ')
    },
    countDifferenceText() {
      const counted = parseWholeNumberInput(this.countedText)
      if (counted === null) {
        return 'Sisesta, mitu tükki on tegelikult olemas.'
      }
      const difference = counted - this.product.stockQty
      if (difference === 0) {
        return 'Klapib süsteemiga.'
      }
      return 'Vahe ' + (difference > 0 ? '+' + difference : '−' + Math.abs(difference)) + ' tk.'
    }
  },
  methods: {
    // There is no single-product endpoint: the admin list is small, take the product from it
    loadProduct() {
      this.isLoading = true
      this.loadError = ''
      this.isConflict = false
      AdminProductService.getProducts()
        .then(response => this.setProduct(response.data))
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    changeDelivery(amount) {
      this.deliveryQuantity = Math.min(MAX_QUANTITY, Math.max(0, this.deliveryQuantity + amount))
    },
    saveDelivery() {
      const costText = this.deliveryUnitCost.trim()
      const unitCostCents = costText === '' ? null : parseEuroInput(costText)
      if (costText !== '' && (unitCostCents === null || unitCostCents > MAX_UNIT_COST_CENTS)) {
        this.deliveryError = 'Ühiku hind eurodes, nt 1,20 (või jäta tühjaks).'
        return
      }
      this.startSaving('delivery')
      const quantity = this.deliveryQuantity
      const line = { productId: this.product.id, quantity: quantity, unitCostCents: unitCostCents }
      AdminStockService.recordDelivery({ lines: [line], note: null })
        .then(response => {
          this.product.stockQty = response.data[0].stockQty
          this.deliveryQuantity = 0
          this.deliveryUnitCost = ''
          this.successMessage = 'Tarne salvestatud: +' + quantity + ' tk.'
        })
        .catch(error => this.deliveryError = this.messageFor(error))
        .finally(() => this.isSavingDelivery = false)
    },
    saveCount() {
      const counted = parseWholeNumberInput(this.countedText)
      if (counted === null) {
        this.countError = 'Loetud kogus on täisarv 0 või rohkem.'
        return
      }
      this.startSaving('count')
      AdminStockService.recordStocktake({ lines: [{ productId: this.product.id, countedQty: counted }], note: null })
        .then(response => {
          const result = response.data[0]
          this.product.stockQty = result.countedQty
          this.countedText = ''
          this.successMessage = result.difference === 0
            ? 'Loendus salvestatud: klapib süsteemiga.'
            : 'Loendus salvestatud: ' + result.previousStockQty + ' → ' + result.countedQty + ' tk.'
        })
        .catch(error => this.countError = this.messageFor(error))
        .finally(() => this.isSavingCount = false)
    },
    writeOff(writeOffLine) {
      this.startSaving('writeOff')
      const request = { lines: [{ productId: this.product.id, quantity: writeOffLine.quantity }], note: writeOffLine.note }
      AdminStockService.recordWriteOff(request)
        .then(response => {
          this.product.stockQty = response.data[0].stockQty
          this.successMessage = 'Maha kantud ' + writeOffLine.quantity + ' tk.'
          this.writeOffFormKey++
        })
        .catch(error => this.writeOffError = this.messageFor(error))
        .finally(() => this.isWritingOff = false)
    },
    saveProduct(productRequest) {
      this.updateProduct(productRequest, 'Muudatused salvestatud.')
    },
    toggleVisibility() {
      const active = !this.product.active
      this.updateProduct(toProductUpdateRequest(this.product, { active: active }),
        active ? 'Toode on jälle ostuvaates.' : 'Toode on ostuvaatest peidetud.')
    },
    updateProduct(productRequest, message) {
      this.startSaving('product')
      AdminProductService.updateProduct(this.product.id, productRequest)
        .then(response => {
          this.product = response.data
          this.successMessage = message
        })
        .catch(error => this.handleProductError(error))
        .finally(() => this.isSavingProduct = false)
    },
    setProduct(products) {
      this.product = products.find(product => product.id === this.productId) || null
      if (this.product === null) {
        this.loadError = 'Sellist toodet valitud linnas ei leitud.'
      }
    },
    // One action at a time: clear the messages of the others
    startSaving(action) {
      this.successMessage = ''
      this.isConflict = false
      this.deliveryError = ''
      this.countError = ''
      this.writeOffError = ''
      this.productError = ''
      this.isSavingDelivery = action === 'delivery'
      this.isSavingCount = action === 'count'
      this.isWritingOff = action === 'writeOff'
      this.isSavingProduct = action === 'product'
    },
    handleProductError(error) {
      if (error.response && error.response.status === HTTP_CONFLICT) {
        this.isConflict = true
        return
      }
      this.productError = this.messageFor(error)
    },
    messageFor(error) {
      if (!error.response) {
        return getErrorMessageFor(error)
      }
      return getErrorMessage((error.response.data || {}).errorCode)
    }
  },
  beforeMount() {
    this.loadProduct()
  }
}
</script>

<style scoped>
.product-page {
  max-width: 640px;
}

.back-link {
  align-self: flex-start;
  min-height: var(--touch-min);
  display: inline-flex;
  align-items: center;
  text-decoration: none;
}

.stock-card {
  padding: 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  border-radius: 14px;
  background: var(--color-surface);
  border: 1px solid var(--color-line);
}

.stock-card-value {
  display: flex;
  align-items: center;
  gap: 10px;
}

.stock-number {
  font-family: var(--font-display);
  font-size: 34px;
  font-weight: 700;
}

.section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.section h2 {
  font-size: 20px;
}

.stepper {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 18px;
}

.stepper-button {
  width: 60px;
  height: 60px;
  border-radius: 14px;
  border: 1px solid var(--color-line-strong);
  background: var(--color-surface-raised);
  color: var(--color-text);
  font-size: 30px;
  font-weight: 600;
}

.stepper-button:disabled {
  opacity: 0.4;
}

.stepper-value {
  min-width: 64px;
  font-family: var(--font-display);
  font-size: 40px;
  font-weight: 700;
  text-align: center;
}

.quick-buttons {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.quick-buttons .btn {
  padding: 0 6px;
  white-space: nowrap;
}

.conflict {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
</style>
