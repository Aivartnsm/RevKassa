<template>
  <form class="product-form" novalidate @submit.prevent="save">
    <label class="field field--wide">
      Nimi
      <input v-model.trim="form.name" class="input-compact" maxlength="100" placeholder="nt Saku Tume"
             :aria-invalid="invalidField === 'name'">
    </label>
    <label class="field">
      Stiil
      <input v-model.trim="form.style" class="input-compact" maxlength="50" placeholder="nt tume laager">
    </label>
    <label class="field field--narrow">
      Maht (ml)
      <input v-model="form.volumeMl" class="input-compact" inputmode="numeric" placeholder="500"
             :aria-invalid="invalidField === 'volumeMl'">
    </label>
    <label class="field field--narrow">
      Hind (€)
      <input v-model="form.price" class="input-compact" inputmode="decimal" placeholder="2,50"
             :aria-invalid="invalidField === 'price'">
    </label>
    <label class="field field--narrow">
      Ostuhind (€)
      <input v-model="form.cost" class="input-compact" inputmode="decimal" placeholder="valikuline"
             :aria-invalid="invalidField === 'cost'">
    </label>
    <label class="field field--narrow">
      Hoiatus alla (tk)
      <input v-model="form.lowStockThreshold" class="input-compact" inputmode="numeric"
             :aria-invalid="invalidField === 'lowStockThreshold'">
    </label>
    <label class="field field--narrow">
      Järjekord ostuvaates
      <input v-model="form.sortOrder" class="input-compact" inputmode="numeric"
             :aria-invalid="invalidField === 'sortOrder'">
    </label>

    <p class="form-hint text-muted">
      <template v-if="product">Uus hind kehtib järgmistele ostudele; varasemad ostud jäävad vana hinnaga. </template>
      Ostuhinda näeb ainult admin (müügiaruande marginaal). Laoseisu muudavad tarne ja inventuur.
    </p>
    <p v-if="shownError" class="form-error form-message" role="alert">{{ shownError }}</p>

    <div class="form-buttons">
      <button v-if="canCancel" type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Loobu</button>
      <button type="submit" class="btn btn-primary btn-save" :disabled="isSaving">{{ saveLabel }}</button>
    </div>
  </form>
</template>

<script>
import { centsToEuroInput, parseEuroInput, parseWholeNumberInput } from '@/utils/format'

const MAX_QUANTITY = 10000
const DEFAULT_LOW_STOCK = 6

export default {
  name: 'ProductForm',
  props: {
    // The product being edited; null for a new one
    product: {
      type: Object,
      default: null
    },
    // Suggested place in the buy view for a new product
    defaultSortOrder: {
      type: Number,
      default: 0
    },
    saveLabel: {
      type: String,
      default: 'Salvesta'
    },
    canCancel: {
      type: Boolean,
      default: true
    },
    isSaving: {
      type: Boolean,
      default: false
    },
    // From the server, shown under the fields
    errorMessage: {
      type: String,
      default: ''
    }
  },
  emits: ['event-save', 'event-cancel'],
  data() {
    return {
      form: this.formFor(this.product),
      validationMessage: '',
      invalidField: ''
    }
  },
  computed: {
    shownError() {
      return this.validationMessage || this.errorMessage
    }
  },
  watch: {
    // Another product opened, or the same one saved with a new version
    product(product) {
      this.form = this.formFor(product)
      this.validationMessage = ''
      this.invalidField = ''
    }
  },
  methods: {
    save() {
      const problem = this.findProblem()
      this.invalidField = problem ? problem.field : ''
      this.validationMessage = problem ? problem.message : ''
      if (!problem) {
        this.$emit('event-save', this.toRequest())
      }
    },
    // The first field that is not right, in the order of the form
    findProblem() {
      if (this.form.name === '') {
        return { field: 'name', message: 'Sisesta toote nimi.' }
      }
      if (this.form.volumeMl !== '' && !this.isQuantity(this.form.volumeMl, 1)) {
        return { field: 'volumeMl', message: 'Maht on milliliitrites, täisarv 1–10 000 (või jäta tühjaks).' }
      }
      const priceCents = parseEuroInput(this.form.price)
      if (priceCents === null || priceCents === 0) {
        return { field: 'price', message: 'Sisesta hind eurodes, nt 2,50.' }
      }
      if (this.form.cost !== '' && parseEuroInput(this.form.cost) === null) {
        return { field: 'cost', message: 'Ostuhind eurodes, nt 1,20 (või jäta tühjaks).' }
      }
      if (!this.isQuantity(this.form.lowStockThreshold, 0)) {
        return { field: 'lowStockThreshold', message: 'Hoiatuse piir on täisarv 0–10 000.' }
      }
      if (!this.isQuantity(this.form.sortOrder, 0)) {
        return { field: 'sortOrder', message: 'Järjekord on täisarv 0–10 000.' }
      }
      return null
    },
    isQuantity(text, min) {
      const number = parseWholeNumberInput(text)
      return number !== null && number >= min && number <= MAX_QUANTITY
    },
    toRequest() {
      const request = {
        name: this.form.name,
        style: this.form.style === '' ? null : this.form.style,
        volumeMl: this.form.volumeMl === '' ? null : parseWholeNumberInput(this.form.volumeMl),
        priceCents: parseEuroInput(this.form.price),
        costCents: this.form.cost === '' ? null : parseEuroInput(this.form.cost),
        lowStockThreshold: parseWholeNumberInput(this.form.lowStockThreshold),
        sortOrder: parseWholeNumberInput(this.form.sortOrder),
        active: this.product ? this.product.active : true
      }
      if (this.product) {
        request.version = this.product.version
      }
      return request
    },
    formFor(product) {
      if (!product) {
        return {
          name: '', style: '', volumeMl: '', price: '', cost: '',
          lowStockThreshold: String(DEFAULT_LOW_STOCK), sortOrder: String(this.defaultSortOrder)
        }
      }
      return {
        name: product.name,
        style: product.style || '',
        volumeMl: product.volumeMl === null ? '' : String(product.volumeMl),
        price: centsToEuroInput(product.priceCents),
        cost: centsToEuroInput(product.costCents),
        lowStockThreshold: String(product.lowStockThreshold),
        sortOrder: String(product.sortOrder)
      }
    }
  }
}
</script>

<style scoped>
.product-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px;
}

.field {
  flex: 1 1 140px;
}

.field--wide {
  flex: 2 1 220px;
}

.field--narrow {
  flex: 0 1 130px;
}

.field .input-compact {
  width: 100%;
}

.form-hint,
.form-message {
  flex: 1 1 100%;
  font-size: 14px;
}

.form-buttons {
  flex: 1 1 100%;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

/* Phone: one field per row, full-width buttons */
@media (max-width: 767px) {
  .field,
  .field--wide,
  .field--narrow {
    flex: 1 1 100%;
  }

  .form-buttons .btn {
    flex: 1 1 0;
  }
}
</style>
