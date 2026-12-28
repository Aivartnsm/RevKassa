<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Tooted ja laoseis</h1>
      <div class="page-actions">
        <router-link v-if="canDeliver" :to="{ name: 'admin-delivery' }" class="btn btn-secondary">Registreeri tarne</router-link>
        <button v-if="canEdit" type="button" class="btn btn-primary btn-header" @click="openNewProduct">Uus toode</button>
      </div>
    </div>

    <div v-if="isConflict" class="alert-danger conflict" role="alert">
      <span>Keegi muutis seda toodet vahepeal. Laadi uuesti ja tee muudatus siis.</span>
      <button type="button" class="btn btn-secondary" @click="reloadAfterConflict">Laadi uuesti</button>
    </div>
    <p v-else-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>
    <div v-if="successMessage" class="form-success created" role="status">
      <span>{{ successMessage }}</span>
      <!-- A new product can get its picture at once (B50: a product must exist before it has a picture) -->
      <button v-if="newProduct && !newProduct.imageVersion" type="button" class="btn btn-secondary"
              @click="isPickerOpen = true">Vali pilt kogust</button>
    </div>
    <LibraryPickerModal v-if="isPickerOpen" :product="newProduct" @event-chosen="pictureChosen"
                        @event-cancel="isPickerOpen = false" />

    <section v-if="formMode !== ''" class="panel" :aria-label="formTitle">
      <h2 class="panel-title">{{ formTitle }}</h2>
      <ProductForm :product="editedProduct" :default-sort-order="nextSortOrder" :is-saving="isSaving"
                   :error-message="saveError" :save-label="formMode === 'new' ? 'Lisa toode' : 'Salvesta'"
                   @event-save="saveProduct" @event-cancel="closeForm" />
    </section>

    <p v-if="isLoading" class="text-muted" role="status">Laen tooteid…</p>
    <p v-else-if="products.length === 0 && !pageError" class="text-muted">Tooteid pole veel.{{ canEdit ? ' Lisa esimene toode.' : '' }}</p>
    <template v-else>
      <p v-if="canEdit" class="phone-hint text-muted">Puuduta toodet, et registreerida tarne, see üle lugeda, maha kanda või muuta.</p>
      <ProductsTable :products="products" :can-edit="canEdit" :toggling-id="togglingId"
                     @event-edit="openEditProduct" @event-toggle="toggleVisibility" />
    </template>
  </main>
</template>

<script>
import AdminProductService from '@/api-services/AdminProductService'
import ProductForm from '@/components/forms/ProductForm.vue'
import LibraryPickerModal from '@/components/modals/LibraryPickerModal.vue'
import ProductsTable from '@/components/tables/ProductsTable.vue'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { compareProducts, toProductUpdateRequest } from '@/utils/products'

const HTTP_CONFLICT = 409

export default {
  name: 'AdminProductsView',
  components: { LibraryPickerModal, ProductForm, ProductsTable },
  data() {
    return {
      canEdit: canEdit('PRODUCTS'),
      canDeliver: canEdit('DELIVERY'),
      // The product just created, until another message replaces its one
      newProduct: null,
      isPickerOpen: false,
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
    pictureChosen(product) {
      this.isPickerOpen = false
      this.replaceProduct(product)
      this.newProduct = product
      this.successMessage = 'Toode "' + product.name + '" salvestatud koos pildiga.'
    },
    clearMessages() {
      this.successMessage = ''
      this.newProduct = null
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
      const isNew = this.formMode === 'new'
      this.closeForm()
      this.successMessage = 'Toode "' + savedProduct.name + '" salvestatud.'
      this.newProduct = isNew ? savedProduct : null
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
.created {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}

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
