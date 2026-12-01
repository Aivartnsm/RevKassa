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

    <!-- How the buy view draws the product while it has no picture -->
    <fieldset class="shelf-fields">
      <legend>Riiulil ilma pildita</legend>
      <div class="shelf-fields-row">
        <div class="shape-switch" role="radiogroup" aria-label="Kuju">
          <button v-for="(label, shape) in shapeLabels" :key="shape" type="button" role="radio" class="chip"
                  :class="{ 'chip--active': form.shape === shape }" :aria-checked="form.shape === shape"
                  @click="chooseShape(shape)">{{ label }}</button>
        </div>
        <label class="color-field">
          Etiketi värv
          <input v-model="form.labelColor" type="color" class="color-input" @input="form.hasColor = true">
        </label>
        <button v-if="form.hasColor" type="button" class="btn btn-secondary btn-small" @click="form.hasColor = false">
          Eemalda värv
        </button>
        <span v-else class="text-muted">värvi pole (hall)</span>
        <span class="shelf-preview" aria-hidden="true">
          <ProductFigure :product="previewProduct" drawing-only />
        </span>
      </div>
    </fieldset>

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
import ProductFigure from '@/components/common/ProductFigure.vue'
import { centsToEuroInput, parseEuroInput, parseWholeNumberInput } from '@/utils/format'
import { DEFAULT_LABEL_COLOR, SHAPE_BOTTLE, SHAPE_CAN, SHAPE_LABELS } from '@/utils/products'

const MAX_QUANTITY = 10000
const DEFAULT_LOW_STOCK = 6
// The same rule as the server: from 500 ml a bottle, less a can
const BOTTLE_FROM_ML = 500

export default {
  name: 'ProductForm',
  components: { ProductFigure },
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
      invalidField: '',
      shapeLabels: SHAPE_LABELS,
      // A new product's shape follows the volume until the admin picks one
      isShapeChosen: this.product !== null
    }
  },
  computed: {
    shownError() {
      return this.validationMessage || this.errorMessage
    },
    previewProduct() {
      return {
        name: this.form.name || 'Toode',
        shape: this.form.shape,
        labelColor: this.form.hasColor ? this.form.labelColor : null
      }
    }
  },
  watch: {
    // Another product opened, or the same one saved with a new version
    product(product) {
      this.form = this.formFor(product)
      this.validationMessage = ''
      this.invalidField = ''
      this.isShapeChosen = product !== null
    },
    'form.volumeMl'(volumeMl) {
      const volume = parseWholeNumberInput(volumeMl)
      if (!this.isShapeChosen && volume !== null) {
        this.form.shape = volume < BOTTLE_FROM_ML ? SHAPE_CAN : SHAPE_BOTTLE
      }
    }
  },
  methods: {
    chooseShape(shape) {
      this.form.shape = shape
      this.isShapeChosen = true
    },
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
        active: this.product ? this.product.active : true,
        shape: this.form.shape,
        labelColor: this.form.hasColor ? this.form.labelColor.toUpperCase() : null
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
          lowStockThreshold: String(DEFAULT_LOW_STOCK), sortOrder: String(this.defaultSortOrder),
          shape: SHAPE_BOTTLE, hasColor: false, labelColor: DEFAULT_LABEL_COLOR
        }
      }
      return {
        name: product.name,
        style: product.style || '',
        volumeMl: product.volumeMl === null ? '' : String(product.volumeMl),
        price: centsToEuroInput(product.priceCents),
        cost: centsToEuroInput(product.costCents),
        lowStockThreshold: String(product.lowStockThreshold),
        sortOrder: String(product.sortOrder),
        shape: product.shape || SHAPE_BOTTLE,
        hasColor: Boolean(product.labelColor),
        // The colour input needs lower case "#rrggbb"
        labelColor: (product.labelColor || DEFAULT_LABEL_COLOR).toLowerCase()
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

.shelf-fields {
  flex: 1 1 100%;
  margin: 0;
  padding: 12px 14px;
  border: 1px solid var(--color-line);
  border-radius: var(--radius-md);
}

.shelf-fields legend {
  padding: 0 6px;
  font-weight: 600;
}

.shelf-fields-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px 16px;
}

.shape-switch {
  display: flex;
  gap: 6px;
}

.chip {
  min-height: var(--touch-min);
  padding: 0 16px;
  border-radius: 999px;
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text);
  font-weight: 600;
}

.chip--active {
  border-color: var(--color-primary);
  background: var(--color-primary);
}

.color-field {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.color-input {
  width: 56px;
  height: var(--touch-min);
  padding: 2px;
  border: 1px solid var(--color-line-strong);
  border-radius: var(--radius-sm);
  background: var(--color-surface);
}

.btn-small {
  min-height: var(--touch-min);
}

/* The drawing as it stands on the shelf, smaller */
.shelf-preview {
  --shelf-scale: 0.5;
  margin-left: auto;
  padding: 8px 18px 0;
  display: inline-flex;
  align-items: flex-end;
  border-bottom: 6px solid var(--color-surface-raised);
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
