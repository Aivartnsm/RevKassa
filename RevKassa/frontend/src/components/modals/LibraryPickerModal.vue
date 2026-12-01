<template>
  <!-- "Vali kogust": search the image library and give the product one of its pictures (a copy) -->
  <div class="modal-backdrop" @keydown.esc="$emit('event-cancel')">
    <div class="modal" role="dialog" aria-modal="true" aria-labelledby="picker-title">
      <div class="modal-header">
        <h2 id="picker-title">Vali pilt: {{ product.name }}</h2>
        <button type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Sulge</button>
      </div>
      <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
      <div class="modal-body">
        <LibraryImageSearch :initial-search="initialSearch" autofocus>
          <template #image="{ image, thumbnailUrl }">
            <button type="button" class="pick" :disabled="isBusy" :aria-label="'Vali pilt: ' + image.name"
                    @click="choose(image)">
              <span class="pick-stage">
                <img :src="thumbnailUrl" alt="" loading="lazy" draggable="false">
              </span>
              <span class="pick-name">{{ image.name }}</span>
            </button>
          </template>
        </LibraryImageSearch>
      </div>
    </div>
  </div>
</template>

<script>
import AdminImageLibraryService from '@/api-services/AdminImageLibraryService'
import LibraryImageSearch from '@/components/common/LibraryImageSearch.vue'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { longestWord } from '@/utils/products'

export default {
  name: 'LibraryPickerModal',
  components: { LibraryImageSearch },
  props: {
    product: {
      type: Object,
      required: true
    }
  },
  emits: ['event-chosen', 'event-cancel'],
  data() {
    return {
      isBusy: false,
      errorMessage: ''
    }
  },
  computed: {
    // The name's longest word ("A. Le Coq Premium" → "Premium") finds the product among its relatives; the whole
    // name would often find nothing, or only a look-alike such as the alcohol-free one
    initialSearch() {
      return longestWord(this.product.name)
    }
  },
  methods: {
    // The product answers with its new imageVersion
    choose(image) {
      this.isBusy = true
      this.errorMessage = ''
      AdminImageLibraryService.useForProduct(this.product.id, image.imageId)
        .then(response => this.$emit('event-chosen', response.data))
        .catch(error => this.errorMessage = getErrorMessageFor(error))
        .finally(() => this.isBusy = false)
    }
  }
}
</script>

<style scoped>
.modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 50;
  padding: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.7);
}

.modal {
  width: 100%;
  max-width: 920px;
  max-height: calc(100dvh - 40px);
  padding: 20px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 12px;
  border-radius: var(--radius-lg);
  border: 1px solid var(--color-line-strong);
  background: var(--color-surface);
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.modal-header h2 {
  font-size: 22px;
}

.modal-body {
  overflow-y: auto;
  min-height: 0;
}

.pick {
  width: 100%;
  height: 100%;
  padding: 8px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-radius: var(--radius-md);
  border: 2px solid var(--color-line);
  background: var(--color-bg);
  color: var(--color-text);
  font: inherit;
  cursor: pointer;
}

.pick:hover:not(:disabled),
.pick:focus-visible {
  border-color: var(--color-accent);
}

.pick-stage {
  height: 132px;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  border-bottom: 6px solid var(--color-surface-raised);
}

.pick-stage img {
  max-height: 124px;
  max-width: 100%;
  object-fit: contain;
  filter: drop-shadow(0 8px 10px rgba(0, 0, 0, 0.55));
}

.pick-name {
  font-size: 14px;
  font-weight: 700;
  line-height: 1.2;
  overflow-wrap: anywhere;
}
</style>
