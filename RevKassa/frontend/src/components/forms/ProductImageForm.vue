<template>
  <!-- The product's picture in the buy view: choose, preview, save or remove -->
  <div class="image-form">
    <div class="preview-row">
      <div class="preview-box" :class="{ 'preview-box--empty': !shownUrl }">
        <img v-if="shownUrl" :src="shownUrl" :alt="'Pilt: ' + product.name">
        <span v-else class="text-muted">Pilti pole</span>
      </div>
      <p class="text-muted hint">
        Pilt seisab ostuvaates riiulil. Parim on läbipaistva taustaga PNG või WebP, ainult toode: tühjad servad
        lõigatakse ise ära. Ilma pildita joonistatakse pudel või purk etiketi värviga.
      </p>
    </div>

    <input ref="fileInput" class="visually-hidden" type="file" accept="image/jpeg,image/png,image/webp"
           :aria-label="'Vali pilt: ' + product.name" @change="choose">
    <div class="buttons">
      <button type="button" class="btn btn-secondary" :disabled="isBusy" @click="$refs.fileInput.click()">
        {{ currentUrl ? 'Vali uus pilt' : 'Vali pilt' }}
      </button>
      <template v-if="pendingPicture">
        <button type="button" class="btn btn-primary" :disabled="isBusy" @click="save">Salvesta pilt</button>
        <button type="button" class="btn-link" :disabled="isBusy" @click="clearPending">Loobu</button>
      </template>
      <button v-if="!pendingPicture" type="button" class="btn btn-secondary" :disabled="isBusy" @click="isPickerOpen = true">
        Vali kogust
      </button>
      <button v-if="!pendingPicture && currentUrl" type="button" class="btn-link remove" :disabled="isBusy" @click="remove">Eemalda pilt</button>
    </div>
    <LibraryPickerModal v-if="isPickerOpen" :product="product" @event-chosen="chosenFromLibrary"
                        @event-cancel="isPickerOpen = false" />
    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
  </div>
</template>

<script>
import AdminProductService from '@/api-services/AdminProductService'
import LibraryPickerModal from '@/components/modals/LibraryPickerModal.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { fitWithin, productImageUrl, UPLOAD_MAX_SIDE } from '@/utils/products'

const MAX_FILE_BYTES = 20 * 1024 * 1024
const NOT_A_PICTURE = 'See fail ei sobi pildiks. Vali JPEG-, PNG- või WebP-pilt.'

export default {
  name: 'ProductImageForm',
  components: { LibraryPickerModal },
  props: {
    product: {
      type: Object,
      required: true
    }
  },
  // The product after a change: new imageVersion, same version (an open product form can still save)
  emits: ['event-image-changed'],
  data() {
    return {
      isPickerOpen: false,
      // Shrunk in the browser, waiting for "Salvesta pilt"
      pendingPicture: null,
      pendingUrl: null,
      isBusy: false,
      errorMessage: '',
      successMessage: ''
    }
  },
  computed: {
    currentUrl() {
      return productImageUrl(this.product)
    },
    shownUrl() {
      return this.pendingUrl || this.currentUrl
    }
  },
  methods: {
    // The browser draws the picture smaller first: a phone photo of several MB becomes ~100 KB, it turns the right
    // way up, and WebP becomes something the server reads
    choose(event) {
      const file = event.target.files[0]
      event.target.value = ''
      this.errorMessage = ''
      this.successMessage = ''
      if (!file) {
        return
      }
      if (!file.type.startsWith('image/') || file.size > MAX_FILE_BYTES) {
        this.errorMessage = NOT_A_PICTURE
        return
      }
      this.isBusy = true
      this.shrink(file)
        .then(picture => {
          this.clearPending()
          this.pendingPicture = picture
          this.pendingUrl = URL.createObjectURL(picture)
        })
        .catch(() => this.errorMessage = NOT_A_PICTURE)
        .finally(() => this.isBusy = false)
    },
    shrink(file) {
      return createImageBitmap(file).then(bitmap => {
        const size = fitWithin(bitmap.width, bitmap.height, UPLOAD_MAX_SIDE)
        const canvas = document.createElement('canvas')
        canvas.width = size.width
        canvas.height = size.height
        canvas.getContext('2d').drawImage(bitmap, 0, 0, size.width, size.height)
        bitmap.close()
        // PNG and WebP may be transparent: keep that; photos go as JPEG
        const type = file.type === 'image/jpeg' ? 'image/jpeg' : 'image/png'
        return new Promise((resolve, reject) => canvas.toBlob(blob => (blob ? resolve(blob) : reject(new Error('toBlob'))), type, 0.9))
      })
    },
    chosenFromLibrary(product) {
      this.isPickerOpen = false
      this.successMessage = 'Pilt valitud kogust.'
      this.errorMessage = ''
      this.$emit('event-image-changed', product)
    },
    save() {
      this.run(AdminProductService.saveImage(this.product.id, this.pendingPicture), response => {
        this.clearPending()
        this.successMessage = 'Pilt salvestatud.'
        this.$emit('event-image-changed', response.data)
      })
    },
    remove() {
      this.run(AdminProductService.removeImage(this.product.id), () => {
        this.successMessage = 'Pilt eemaldatud.'
        this.$emit('event-image-changed', { ...this.product, imageVersion: null })
      })
    },
    run(request, onSuccess) {
      this.isBusy = true
      this.errorMessage = ''
      this.successMessage = ''
      request
        .then(onSuccess)
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isBusy = false)
    },
    clearPending() {
      if (this.pendingUrl) {
        URL.revokeObjectURL(this.pendingUrl)
      }
      this.pendingPicture = null
      this.pendingUrl = null
    }
  },
  beforeUnmount() {
    this.clearPending()
  }
}
</script>

<style scoped>
.image-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.preview-row {
  display: flex;
  align-items: center;
  gap: 16px;
}

.preview-box {
  flex: 0 0 auto;
  width: 120px;
  height: 120px;
  padding: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-line);
  background: var(--color-surface-raised);
}

.preview-box--empty {
  border-style: dashed;
  font-size: 14px;
}

.preview-box img {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
}

.hint {
  font-size: 14px;
}

.buttons {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.buttons .btn-link {
  min-height: var(--touch-min);
}

.remove {
  color: var(--color-text-muted);
}
</style>
