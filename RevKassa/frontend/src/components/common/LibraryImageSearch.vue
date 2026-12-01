<template>
  <!-- Search the image library and page through it. Each picture is drawn by the parent (slot "image"),
       so the library page can offer rename and delete and the product form a "Vali" button. -->
  <div class="library-search">
    <label class="field search-field">
      Otsi
      <input ref="searchInput" v-model="searchText" type="search" class="input-compact" maxlength="100"
             placeholder="nt porter, le coq, joulu">
    </label>

    <p v-if="errorMessage" class="alert-danger" role="alert">{{ errorMessage }}</p>
    <p v-if="isLoading && images.length === 0" class="text-muted" role="status">Laen pilte…</p>
    <p v-else-if="!isLoading && !errorMessage && images.length === 0" class="text-muted">
      {{ appliedSearch ? 'Sellise nimega pilti pole.' : 'Kogus pole veel pilte.' }}
    </p>

    <ul v-if="images.length > 0" class="image-grid" :class="{ 'is-loading': isLoading }">
      <li v-for="image in images" :key="image.imageId" class="image-cell">
        <slot name="image" :image="image" :thumbnail-url="thumbnailUrl(image.imageId)"></slot>
      </li>
    </ul>
    <button v-if="hasNext" type="button" class="btn btn-secondary more" :disabled="isLoading" @click="load(page + 1)">
      Näita veel
    </button>
  </div>
</template>

<script>
import AdminImageLibraryService from '@/api-services/AdminImageLibraryService'
import { getErrorMessageFor } from '@/utils/errorMessages'

// Wait this long after the last key before searching, so typing a name sends one request, not one per letter
const SEARCH_DELAY_MS = 300

export default {
  name: 'LibraryImageSearch',
  props: {
    // The search to start with, e.g. the product's name
    initialSearch: {
      type: String,
      default: ''
    },
    autofocus: {
      type: Boolean,
      default: false
    }
  },
  expose: ['reload', 'removeImage', 'replaceImage'],
  data() {
    return {
      searchText: this.initialSearch,
      appliedSearch: this.initialSearch.trim(),
      searchTimerId: null,
      images: [],
      page: 0,
      hasNext: false,
      isLoading: false,
      errorMessage: '',
      // Only the answer to the latest request is shown: an older, slower one must not overwrite it
      requestNumber: 0
    }
  },
  watch: {
    searchText() {
      clearTimeout(this.searchTimerId)
      this.searchTimerId = setTimeout(() => {
        this.appliedSearch = this.searchText.trim()
        this.load(0)
      }, SEARCH_DELAY_MS)
    }
  },
  methods: {
    load(page) {
      const requestNumber = ++this.requestNumber
      this.isLoading = true
      AdminImageLibraryService.getImages(this.appliedSearch, page)
        .then(response => {
          if (requestNumber === this.requestNumber) {
            this.showPage(response.data)
          }
        })
        .catch(error => {
          if (requestNumber === this.requestNumber) {
            this.errorMessage = getErrorMessageFor(error)
          }
        })
        .finally(() => {
          if (requestNumber === this.requestNumber) {
            this.isLoading = false
          }
        })
    },
    // A later page is added below the pictures already shown
    showPage(imagePage) {
      this.images = imagePage.page === 0 ? imagePage.images : [...this.images, ...imagePage.images]
      this.page = imagePage.page
      this.hasNext = imagePage.hasNext
      this.errorMessage = ''
    },
    reload() {
      this.load(0)
    },
    removeImage(imageId) {
      this.images = this.images.filter(image => image.imageId !== imageId)
    },
    replaceImage(changed) {
      this.images = this.images.map(image => (image.imageId === changed.imageId ? changed : image))
    },
    thumbnailUrl(imageId) {
      return AdminImageLibraryService.thumbnailUrl(imageId)
    }
  },
  beforeMount() {
    this.load(0)
  },
  mounted() {
    if (this.autofocus) {
      this.$refs.searchInput.focus()
    }
  },
  beforeUnmount() {
    clearTimeout(this.searchTimerId)
  }
}
</script>

<style scoped>
.library-search {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.search-field {
  max-width: 420px;
}

.search-field .input-compact {
  width: 100%;
}

.image-grid {
  margin: 0;
  padding: 0;
  list-style: none;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(132px, 1fr));
  gap: 10px;
}

.image-cell {
  min-width: 0;
}

.is-loading {
  opacity: 0.6;
}

.more {
  align-self: flex-start;
}
</style>
