<template>
  <main class="admin-page library-page">
    <h1>Pildikogu</h1>
    <p class="text-muted">
      Toodete pildid, mille hulgast valid toote vormis "Vali kogust". Parim on läbipaistva taustaga PNG või WebP,
      ainult toode: tühjad servad lõigatakse ise ära. Nimi tuleb failinimest, seda saab muuta. Tootele valitud pilt
      kopeeritakse, nii et siin muutmine või kustutamine tooteid ei muuda.
    </p>

    <section v-if="canEdit" class="card upload-card" aria-labelledby="upload-title"
             :class="{ 'upload-card--drag': isDragging }"
             @dragover.prevent="isDragging = true" @dragleave="isDragging = false" @drop.prevent="dropFiles">
      <h2 id="upload-title">Lisa pilte</h2>
      <p class="text-muted">Lohista failid siia või vali need. Korraga võib valida palju.</p>
      <input ref="fileInput" class="visually-hidden" type="file" multiple accept="image/png,image/webp,image/jpeg"
             aria-label="Vali pildid" @change="chooseFiles">
      <div class="upload-row">
        <button type="button" class="btn btn-primary" :disabled="isUploading" @click="$refs.fileInput.click()">Vali failid</button>
        <span v-if="uploadTotal > 0" class="upload-progress" role="status">
          {{ uploadDone }} / {{ uploadTotal }}<template v-if="!isUploading"> · valmis</template>
        </span>
      </div>
      <progress v-if="isUploading" class="upload-bar" :value="uploadDone" :max="uploadTotal"></progress>
      <div v-if="failedUploads.length > 0" class="alert-danger" role="alert">
        <strong>Ei lisatud ({{ failedUploads.length }}):</strong>
        <ul class="failed-list">
          <li v-for="failed in failedUploads" :key="failed.name">{{ failed.name }} – {{ failed.reason }}</li>
        </ul>
      </div>
    </section>

    <section class="list-section" aria-labelledby="library-title">
      <h2 id="library-title">Kogu</h2>
      <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
      <LibraryImageSearch ref="search">
        <template #image="{ image, thumbnailUrl }">
          <div class="library-item">
            <span class="item-stage">
              <img :src="thumbnailUrl" alt="" loading="lazy" draggable="false">
            </span>
            <form v-if="editedId === image.imageId" class="rename-form" novalidate @submit.prevent="rename(image)">
              <input ref="renameInput" v-model.trim="editedName" class="input-compact" maxlength="100"
                     :aria-label="'Uus nimi: ' + image.name" @keydown.esc="editedId = null">
              <div class="item-buttons">
                <button type="submit" class="btn btn-primary btn-small" :disabled="isBusy || editedName === ''">Salvesta</button>
                <button type="button" class="btn-link" @click="editedId = null">Loobu</button>
              </div>
            </form>
            <template v-else>
              <span class="item-name">{{ image.name }}</span>
              <div v-if="canEdit" class="item-buttons">
                <button type="button" class="btn-link" :aria-label="'Muuda nime: ' + image.name" @click="startRename(image)">Muuda nime</button>
                <button type="button" class="btn-link remove" :aria-label="'Kustuta: ' + image.name" @click="deletedImage = image">Kustuta</button>
              </div>
            </template>
          </div>
        </template>
      </LibraryImageSearch>
    </section>

    <ConfirmModal v-if="deletedImage" title="Kustuta pilt kogust?" confirm-label="Kustuta" is-danger :is-busy="isBusy"
                  :text="'„' + deletedImage.name + '“ kaob kogust. Tooted, millel see pilt on, jäävad oma koopiaga.'"
                  @event-confirm="remove" @event-cancel="deletedImage = null" />
  </main>
</template>

<script>
import AdminImageLibraryService from '@/api-services/AdminImageLibraryService'
import LibraryImageSearch from '@/components/common/LibraryImageSearch.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessageFor } from '@/utils/errorMessages'

const MAX_FILE_BYTES = 5 * 1024 * 1024

export default {
  name: 'AdminImageLibraryView',
  components: { ConfirmModal, LibraryImageSearch },
  data() {
    return {
      canEdit: canEdit('IMAGE_LIBRARY'),
      isDragging: false,
      isUploading: false,
      uploadDone: 0,
      uploadTotal: 0,
      failedUploads: [],
      editedId: null,
      editedName: '',
      deletedImage: null,
      isBusy: false,
      actionError: ''
    }
  },
  methods: {
    chooseFiles(event) {
      this.upload([...event.target.files])
      event.target.value = ''
    },
    dropFiles(event) {
      this.isDragging = false
      this.upload([...event.dataTransfer.files].filter(file => file.type.startsWith('image/')))
    },
    // One file per request, one after the other: the server prepares each picture, and the bar shows the progress
    async upload(files) {
      if (files.length === 0 || this.isUploading) {
        return
      }
      this.isUploading = true
      this.uploadDone = 0
      this.uploadTotal = files.length
      this.failedUploads = []
      for (const file of files) {
        await this.uploadOne(file)
        this.uploadDone++
      }
      this.isUploading = false
      this.$refs.search.reload()
    },
    uploadOne(file) {
      if (file.size > MAX_FILE_BYTES) {
        this.failedUploads.push({ name: file.name, reason: 'suurem kui 5 MB' })
        return Promise.resolve()
      }
      return AdminImageLibraryService.addImage(file)
        .catch(error => this.failedUploads.push({ name: file.name, reason: getErrorMessageFor(error) }))
    },
    startRename(image) {
      this.editedId = image.imageId
      this.editedName = image.name
      this.actionError = ''
      this.$nextTick(() => {
        const input = [this.$refs.renameInput].flat()[0]
        if (input) {
          input.focus()
        }
      })
    },
    rename(image) {
      this.isBusy = true
      AdminImageLibraryService.renameImage(image.imageId, this.editedName)
        .then(response => {
          this.$refs.search.replaceImage(response.data)
          this.editedId = null
        })
        .catch(error => this.actionError = getErrorMessageFor(error))
        .finally(() => this.isBusy = false)
    },
    remove() {
      const image = this.deletedImage
      this.isBusy = true
      AdminImageLibraryService.deleteImage(image.imageId)
        .then(() => this.$refs.search.removeImage(image.imageId))
        .catch(error => this.actionError = getErrorMessageFor(error))
        .finally(() => {
          this.isBusy = false
          this.deletedImage = null
        })
    }
  }
}
</script>

<style scoped>
.library-page {
  max-width: 1240px;
}

.library-page h2 {
  font-size: 19px;
}

.upload-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  border-style: dashed;
}

.upload-card--drag {
  border-color: var(--color-accent);
  background: #1A2E22;
}

.upload-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
}

.upload-progress {
  font-weight: 700;
}

.upload-bar {
  width: 100%;
  height: 10px;
  accent-color: var(--color-primary);
}

.failed-list {
  margin: 6px 0 0;
  padding-left: 20px;
}

.list-section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.library-item {
  height: 100%;
  padding: 8px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-line);
  background: var(--color-surface);
}

/* The picture standing as in the buy view */
.item-stage {
  height: 132px;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.item-stage img {
  max-height: 124px;
  max-width: 100%;
  object-fit: contain;
  filter: drop-shadow(0 8px 10px rgba(0, 0, 0, 0.55));
}

.item-name {
  font-weight: 700;
  font-size: 14px;
  line-height: 1.2;
  overflow-wrap: anywhere;
}

.item-buttons {
  margin-top: auto;
  display: flex;
  flex-wrap: wrap;
  gap: 4px 10px;
}

.item-buttons .btn-link {
  min-height: var(--touch-min);
  font-size: 14px;
}

.remove {
  color: var(--color-debt);
}

.rename-form {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.rename-form .input-compact {
  width: 100%;
}

.btn-small {
  min-height: var(--touch-min);
  padding: 0 12px;
}
</style>
