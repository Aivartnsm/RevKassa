<template>
  <form class="write-off-form" novalidate @submit.prevent="save">
    <label v-if="products.length > 1" class="field field--product">
      Toode
      <select v-model="productId" class="input-compact" :aria-invalid="invalidField === 'product'">
        <option :value="null" disabled>Vali toode</option>
        <option v-for="product in products" :key="product.id" :value="product.id">
          {{ product.name }} ({{ product.stockQty }} tk)
        </option>
      </select>
    </label>
    <label class="field field--quantity">
      Kogus (tk)
      <input v-model="quantity" class="input-compact" inputmode="numeric" placeholder="1"
             :aria-invalid="invalidField === 'quantity'">
    </label>
    <label class="field field--note">
      Põhjus (kohustuslik)
      <input v-model.trim="note" class="input-compact" maxlength="500" placeholder="nt pudel kukkus maha"
             :aria-invalid="invalidField === 'note'">
    </label>
    <button type="submit" class="btn btn-secondary btn-write-off" :disabled="isSaving">Kanna maha</button>
    <p v-if="shownError" class="form-error form-message" role="alert">{{ shownError }}</p>
  </form>
</template>

<script>
import { parseWholeNumberInput } from '@/utils/format'

const MAX_QUANTITY = 10000

export default {
  name: 'WriteOffForm',
  props: {
    // One product: no picker. Several: the admin picks one.
    products: {
      type: Array,
      required: true
    },
    isSaving: {
      type: Boolean,
      default: false
    },
    errorMessage: {
      type: String,
      default: ''
    }
  },
  // { productId, quantity, note }; the parent re-creates the form (key) after a successful save
  emits: ['event-save'],
  data() {
    return {
      productId: this.products.length === 1 ? this.products[0].id : null,
      quantity: '1',
      note: '',
      validationMessage: '',
      invalidField: ''
    }
  },
  computed: {
    shownError() {
      return this.validationMessage || this.errorMessage
    }
  },
  methods: {
    save() {
      const problem = this.findProblem()
      this.invalidField = problem ? problem.field : ''
      this.validationMessage = problem ? problem.message : ''
      if (!problem) {
        this.$emit('event-save', { productId: this.productId, quantity: parseWholeNumberInput(this.quantity), note: this.note })
      }
    },
    findProblem() {
      if (this.productId === null) {
        return { field: 'product', message: 'Vali toode.' }
      }
      const quantity = parseWholeNumberInput(this.quantity)
      if (quantity === null || quantity < 1 || quantity > MAX_QUANTITY) {
        return { field: 'quantity', message: 'Kogus on täisarv vähemalt 1.' }
      }
      if (this.note === '') {
        return { field: 'note', message: 'Kirjuta põhjus: see jääb laoajalukku.' }
      }
      return null
    }
  }
}
</script>

<style scoped>
.write-off-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
}

.field .input-compact {
  width: 100%;
}

.field--product {
  flex: 2 1 220px;
}

.field--quantity {
  flex: 0 1 110px;
}

.field--note {
  flex: 3 1 240px;
}

.form-message {
  flex: 1 1 100%;
  font-size: 14px;
}

@media (max-width: 767px) {
  .field--product,
  .field--quantity,
  .field--note,
  .btn-write-off {
    flex: 1 1 100%;
  }
}
</style>
