<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Tooted ja laoseis</h1>
      <div class="page-actions">
        <router-link :to="{ name: 'admin-delivery' }" class="btn btn-secondary">Registreeri tarne</router-link>
        <button type="button" class="btn btn-primary btn-header" @click="openNewProduct">Uus toode</button>
      </div>
    </div>

    <div v-if="isConflict" class="alert-danger conflict" role="alert">
      <span>Keegi muutis seda toodet vahepeal. Laadi uuesti ja tee muudatus siis.</span>
      <button type="button" class="btn btn-secondary" @click="reloadAfterConflict">Laadi uuesti</button>
    </div>
    <p v-else-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>
    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>

    <section v-if="formMode !== ''" class="panel" :aria-label="formTitle">
      <h2 class="panel-title">{{ formTitle }}</h2>
      <ProductForm :product="editedProduct" :default-sort-order="nextSortOrder" :is-saving="isSaving"
                   :error-message="saveError" :save-label="formMode === 'new' ? 'Lisa toode' : 'Salvesta'"
                   @event-save="saveProduct" @event-cancel="closeForm" />
    </section>

    <p v-if="isLoading" class="text-muted" role="status">Laen tooteid…</p>
    <p v-else-if="products.length === 0 && !pageError" class="text-muted">Tooteid pole veel. Lisa esimene toode.</p>
    <template v-else>
      <p class="phone-hint text-muted">Puuduta toodet, et registreerida tarne, see üle lugeda, maha kanda või muuta.</p>
      <ProductsTable :products="products" :toggling-id="togglingId"
                     @event-edit="openEditProduct" @event-toggle="toggleVisibility" />
    </template>
  </main>
</template>

<script>
import AdminProductService from '@/api-services/AdminProductService'
import ProductForm from '@/components/forms/ProductForm.vue'
import ProductsTable from '@/components/tables/ProductsTable.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { compareProducts, toProductUpdateRequest } from '@/utils/products'

const HTTP_CONFLICT = 409

export default {
  name: 'AdminProductsView',
  components: { ProductForm, ProductsTable },
  data() {
    return {
      products: [],
      isLoading: false,
      pageError: '',
      successMessage: '',
      // '' (closed), 'new' or 'edit'
      formMode: '',
      editedProduct: null,
      isSaving: false,
      saveError: '',
      isConflict: false,
      togglingId: null
    }
  },
  computed: {
    formTitle() {
      return this.formMode === 'new' ? 'Uus toode' : 'Muuda toodet: ' + this.editedProduct.name
    },
    // A new product goes to the end of the buy view unless the admin changes it
    nextSortOrder() {
      return this.products.reduce((max, product) => Math.max(max, product.sortOrder), 0) + 1
    }
  },
  methods: {
    loadProducts() {
      this.isLoading = true
      this.pageError = ''
      return AdminProductService.getProducts()
        .then(response => this.products = response.data)
        .catch(error => this.pageError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    openNewProduct() {
      this.openForm('new', null)
    },
    openEditProduct(product) {
      this.openForm('edit', product)
    },
    closeForm() {
      this.formMode = ''
      this.editedProduct = null
      this.saveError = ''
    },
    saveProduct(productRequest) {
      this.isSaving = true
      this.clearMessages()
      const request = this.formMode === 'new'
        ? AdminProductService.createProduct(productRequest)
        : AdminProductService.updateProduct(this.editedProduct.id, productRequest)
      request
        .then(response => this.handleSaved(response.data))
        .catch(error => this.handleSaveError(error))
        .finally(() => this.isSaving = false)
    },
    // Show/hide in the buy view: the same update with the loaded version, only active flipped
    toggleVisibility(product) {
      this.togglingId = product.id
      this.clearMessages()
      AdminProductService.updateProduct(product.id, toProductUpdateRequest(product, { active: !product.active }))
        .then(response => this.replaceProduct(response.data))
        .catch(error => this.handleToggleError(error))
        .finally(() => this.togglingId = null)
    },
    reloadAfterConflict() {
      const editedId = this.editedProduct ? this.editedProduct.id : null
      this.isConflict = false
      this.loadProducts().then(() => {
        // Keep the form open on the fresh product, so the admin can make the change again
        const fresh = this.products.find(product => product.id === editedId)
        if (fresh) {
          this.openForm('edit', fresh)
        }
      })
    },
    openForm(mode, product) {
      this.formMode = mode
      this.editedProduct = product
      this.saveError = ''
      this.clearMessages()
    },
    clearMessages() {
      this.successMessage = ''
      this.pageError = ''
      this.isConflict = false
    },
    handleSaved(savedProduct) {
      if (this.formMode === 'new') {
        this.products.push(savedProduct)
        this.products.sort(compareProducts)
      } else {
        this.replaceProduct(savedProduct)
      }
      this.successMessage = 'Toode "' + savedProduct.name + '" salvestatud.'
      this.closeForm()
    },
    handleSaveError(error) {
      if (error.response && error.response.status === HTTP_CONFLICT) {
        this.isConflict = true
        return
      }
      this.saveError = this.messageFor(error)
    },
    handleToggleError(error) {
      if (error.response && error.response.status === HTTP_CONFLICT) {
        this.isConflict = true
        return
      }
      this.pageError = this.messageFor(error)
    },
    messageFor(error) {
      if (!error.response) {
        return getErrorMessageFor(error)
      }
      return getErrorMessage((error.response.data || {}).errorCode)
    },
    replaceProduct(updatedProduct) {
      this.products = this.products.map(product => (product.id === updatedProduct.id ? updatedProduct : product))
      this.products.sort(compareProducts)
    }
  },
  beforeMount() {
    this.loadProducts()
  }
}
</script>

<style scoped>
.btn-header {
  min-height: var(--touch-min);
  font-size: 17px;
}

.panel-title {
  margin-bottom: 14px;
  font-size: 18px;
}

.conflict {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.phone-hint {
  display: none;
}

@media (max-width: 767px) {
  .phone-hint {
    display: block;
    font-size: 14px;
  }
}
</style>
