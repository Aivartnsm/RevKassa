<template>
  <main class="admin-page organisation-page">
    <div class="page-header">
      <h1>Ühingu andmed</h1>
      <router-link :to="{ name: 'admin-payments' }" class="btn btn-secondary">Maksed</router-link>
    </div>
    <p class="text-muted">
      Liikmed näevad neid andmeid makse tegemisel ja arvetel. Saaja nimi peab olema täpselt nagu pangakonto omanik.
      Igal linnal on oma saaja ja IBAN: siin on menüüs valitud linna andmed. IBAN-i muutmisest saadetakse teade kõigile aktiivsetele adminidele.
    </p>

    <p v-if="isLoading" class="text-muted" role="status">Laen…</p>
    <p v-else-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <template v-else>
      <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
      <div v-if="isConflict" class="alert-danger conflict" role="alert">
        <span>Keegi muutis andmeid vahepeal. Laadi uuesti ja tee muudatus siis.</span>
        <button type="button" class="btn btn-secondary" @click="load">Laadi uuesti</button>
      </div>
      <p v-if="organisation.name === null" class="alert-danger" role="status">
        Makseandmed on veel seadistamata: liikmed ei näe, kuhu maksta, ja arveid ei saa saata.
      </p>

      <form class="card organisation-form" novalidate @submit.prevent="save">
        <label class="field">
          Saaja nimi
          <input v-model.trim="form.name" class="input" maxlength="100" placeholder="nt MTÜ Revelia" :disabled="!isAdmin"
                 :aria-invalid="fieldErrors.name !== ''" aria-describedby="name-error">
          <span v-if="fieldErrors.name" id="name-error" class="form-error field-error">{{ fieldErrors.name }}</span>
        </label>
        <label class="field">
          IBAN
          <input v-model="form.iban" class="input iban-input" maxlength="42" autocomplete="off" spellcheck="false" :disabled="!isAdmin"
                 placeholder="EE00 0000 0000 0000 0000" :aria-invalid="fieldErrors.iban !== ''" aria-describedby="iban-error"
                 @blur="form.iban = formatIban(form.iban)">
          <span v-if="fieldErrors.iban" id="iban-error" class="form-error field-error">{{ fieldErrors.iban }}</span>
        </label>
        <p v-if="!isAdmin" class="text-muted">Neid andmeid saab muuta ainult admin.</p>
        <p v-if="saveError" class="form-error" role="alert">{{ saveError }}</p>
        <div class="form-footer">
          <span v-if="organisation.updatedAt" class="text-muted updated">Viimati muudetud {{ formatDate(organisation.updatedAt) }}</span>
          <button v-if="isAdmin" type="submit" class="btn btn-primary" :disabled="isSaving">Salvesta</button>
        </div>
      </form>
    </template>
  </main>
</template>

<script>
import AdminOrganisationService from '@/api-services/AdminOrganisationService'
import { isAdmin } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatIban } from '@/utils/format'

const HTTP_CONFLICT = 409
const INVALID_DATA_IN_FIELDS = 103

export default {
  name: 'AdminOrganisationView',
  data() {
    return {
      isAdmin: isAdmin(),
      organisation: { name: null, iban: null, updatedAt: null, version: null },
      form: { name: '', iban: '' },
      isLoading: false,
      loadError: '',
      isSaving: false,
      saveError: '',
      fieldErrors: { name: '', iban: '' },
      isConflict: false,
      successMessage: ''
    }
  },
  methods: {
    load() {
      this.isLoading = true
      this.loadError = ''
      this.isConflict = false
      AdminOrganisationService.getOrganisation()
        .then(response => this.setOrganisation(response.data))
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    save() {
      this.clearMessages()
      if (!this.isFilled()) {
        return
      }
      this.isSaving = true
      const ibanBefore = this.organisation.iban
      AdminOrganisationService.updateOrganisation({ name: this.form.name, iban: this.form.iban, version: this.organisation.version })
        .then(response => {
          this.setOrganisation(response.data)
          this.successMessage = response.data.iban !== ibanBefore
            ? 'Salvestatud. IBAN-i muutmisest saadeti teade kõigile adminidele.'
            : 'Salvestatud.'
        })
        .catch(error => this.handleSaveError(error))
        .finally(() => this.isSaving = false)
    },
    formatIban(iban) {
      return formatIban(iban)
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    },
    setOrganisation(organisation) {
      this.organisation = organisation
      this.form = { name: organisation.name || '', iban: formatIban(organisation.iban) }
    },
    clearMessages() {
      this.successMessage = ''
      this.saveError = ''
      this.isConflict = false
      this.fieldErrors = { name: '', iban: '' }
    },
    isFilled() {
      if (this.form.name === '') {
        this.fieldErrors.name = 'Sisesta saaja nimi.'
      }
      if (this.form.iban.trim() === '') {
        this.fieldErrors.iban = 'Sisesta IBAN.'
      }
      return this.fieldErrors.name === '' && this.fieldErrors.iban === ''
    },
    // The server checks the IBAN (country, length, check digits) and names the wrong field
    handleSaveError(error) {
      if (error.response && error.response.status === HTTP_CONFLICT) {
        this.isConflict = true
        return
      }
      const apiError = (error.response && error.response.data) || {}
      if (apiError.errorCode === INVALID_DATA_IN_FIELDS && apiError.fieldErrors) {
        this.fieldErrors = {
          name: apiError.fieldErrors.name ? 'Saaja nimi on kohustuslik, kuni 100 märki.' : '',
          iban: apiError.fieldErrors.iban ? 'See ei ole korrektne IBAN. Kontrolli numbreid.' : ''
        }
        return
      }
      this.saveError = error.response ? getErrorMessage(apiError.errorCode) : getErrorMessageFor(error)
    }
  },
  beforeMount() {
    this.load()
  }
}
</script>

<style scoped>
.organisation-page {
  max-width: 760px;
}

.organisation-form {
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.iban-input {
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.5px;
}

.field-error {
  font-size: 14px;
  font-weight: 400;
}

.form-footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.updated {
  font-size: 14px;
}

.conflict {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
</style>
