<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Liikmemaks</h1>
      <div class="page-actions">
        <router-link v-if="canViewInvoices" :to="{ name: 'admin-invoices' }" class="btn btn-secondary">Arved</router-link>
        <button v-if="canEdit && dues" type="button" class="btn btn-secondary" :aria-expanded="isSettingsOpen" @click="toggleSettings">Muuda summasid</button>
      </div>
    </div>
    <p class="text-muted intro">
      Vaata nimekiri üle ja lisa liikmemaksud nõuetena. Nimekirjas on selle linna liikmed, kelle tase maksab liikmemaksu.
      Rakendus ise enam kuutasu ei võta.
    </p>

    <p v-if="successMessage" class="form-success" role="status">
      {{ successMessage }}
      <router-link v-if="addedSource && canViewClaims" :to="{ name: 'admin-claims', query: { source: addedSource } }">Vaata nõudeid</router-link>
    </p>
    <p v-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>

    <form v-if="isSettingsOpen" class="panel settings-form" novalidate @submit.prevent="saveSettings">
      <label class="field">
        Liikmemaks (€)
        <input v-model="settingsForm.dues" class="input-compact" inputmode="decimal" :aria-invalid="invalidSettings.includes('dues')">
      </label>
      <label class="field">
        30-klubi liikmemaks (€)
        <input v-model="settingsForm.clubDues" class="input-compact" inputmode="decimal" :aria-invalid="invalidSettings.includes('clubDues')">
      </label>
      <p class="text-muted form-hint">Kehtib edaspidi lisatavatele nõuetele, juba lisatud nõuded ei muutu.</p>
      <p v-if="settingsError" class="form-error form-hint" role="alert">{{ settingsError }}</p>
      <div class="form-buttons">
        <button type="button" class="btn btn-secondary" @click="isSettingsOpen = false">Loobu</button>
        <button type="submit" class="btn btn-primary" :disabled="isSavingSettings">Salvesta summad</button>
      </div>
    </form>

    <section class="card dues-card" aria-labelledby="dues-title">
      <div class="dues-header">
        <h2 id="dues-title">Lisatavad liikmemaksud</h2>
        <label class="field date-field">
          Kuupäev
          <input v-model="date" class="input-compact" type="date" min="1990-01-01" max="2100-12-31" @change="changeDate">
        </label>
      </div>

      <p v-if="isLoading && !dues" class="text-muted" role="status">Laen nimekirja…</p>
      <template v-if="dues">
        <p v-if="dues.alreadyAddedCount > 0" class="repeat-warning" role="status">
          Selle kuu ({{ monthText }}) liikmemaks on juba lisatud: {{ plural(dues.alreadyAddedCount, 'liige', 'liiget') }}.
        </p>
        <p v-if="payingRows.length === 0" class="text-muted">
          {{ dues.rows.length === 0 ? 'Selles linnas pole ühtegi liiget, kelle tase maksab liikmemaksu (nt ksv! või b!vil!).' : 'Kedagi pole lisada.' }}
        </p>
        <template v-else>
          <div class="dues-summary">
            <div>
              <p class="summary-line">{{ selectedRows.length > 0 ? summary : 'Kedagi pole valitud' }}</p>
              <p class="text-muted summary-note">Kokku {{ formatEuro(totalCents) }} · tähtaeg {{ formatDate(dues.dueDate) }}</p>
            </div>
            <button v-if="canEdit" type="button" class="btn btn-primary btn-add" :disabled="selectedRows.length === 0 || isLoading"
                    @click="isConfirmOpen = true">Lisa liikmemaksud</button>
          </div>
          <ul class="dues-list" :class="{ 'dues-list--loading': isLoading }">
            <li v-for="row in payingRows" :key="row.memberId">
              <component :is="canEdit ? 'label' : 'div'" class="dues-row" :class="{ 'dues-row--left-out': !isSelected(row) }">
                <input v-if="canEdit" type="checkbox" :checked="isSelected(row)" @change="toggle(row)">
                <span class="dues-name">
                  {{ nameOf(row) }}
                  <span class="text-muted dues-meta">{{ row.description }} · {{ row.levelName }}{{ row.active ? '' : ' · konto suletud' }}</span>
                </span>
                <StatusPill v-if="row.alreadyAdded" label="Juba lisatud" tone="muted" />
                <span class="dues-amount">{{ formatEuro(row.amountCents) }}</span>
              </component>
            </li>
          </ul>
        </template>

        <template v-if="freeRows.length > 0">
          <h3>Ei lisata ({{ freeRows.length }})</h3>
          <ul class="dues-list">
            <li v-for="row in freeRows" :key="row.memberId" class="dues-row">
              <span class="dues-name">{{ nameOf(row) }}</span>
              <span class="text-muted free-reason">{{ reasonText(row) }}</span>
            </li>
          </ul>
        </template>
      </template>
    </section>

    <OldFeesPanel @event-changed="loadDues" />

    <ConfirmModal v-if="isConfirmOpen" :title="dues.alreadyAddedCount > 0 ? 'Lisada liikmemaks teist korda?' : 'Lisada liikmemaksud?'"
                  :text="confirmText" :is-danger="dues.alreadyAddedCount > 0" :is-busy="isAdding"
                  :confirm-label="'Lisa ' + plural(selectedRows.length, 'nõue', 'nõuet')"
                  @event-confirm="addDues" @event-cancel="isConfirmOpen = false" />
  </main>
</template>

<script>
import AdminDuesService from '@/api-services/AdminDuesService'
import StatusPill from '@/components/common/StatusPill.vue'
import OldFeesPanel from '@/components/forms/OldFeesPanel.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import { canEdit, canView } from '@/utils/adminRights'
import { currentMonth } from '@/utils/dateRanges'
import { duesReasonText, duesSummary, duesTotalCents } from '@/utils/dues'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { centsToEuroInput, formatDate, formatEuro, formatMonth, parseEuroInput, plural } from '@/utils/format'

const HTTP_CONFLICT = 409
const MAX_AMOUNT_CENTS = 1000000

export default {
  name: 'AdminFeesView',
  components: { ConfirmModal, OldFeesPanel, StatusPill },
  data() {
    return {
      canEdit: canEdit('FEES'),
      canViewInvoices: canView('INVOICES'),
      canViewClaims: canView('CLAIMS'),
      date: currentMonth() + '-01',
      dues: null,
      // Unticked members stay out also when the list is loaded again
      leftOutIds: [],
      isLoading: false,
      // Counts the requests: an answer for a date that is no longer chosen is dropped
      loadNumber: 0,
      pageError: '',
      successMessage: '',
      // The source of the claims just added, for the link to them
      addedSource: '',
      isConfirmOpen: false,
      isAdding: false,
      isSettingsOpen: false,
      settingsForm: { dues: '', clubDues: '' },
      invalidSettings: [],
      settingsError: '',
      isSavingSettings: false
    }
  },
  computed: {
    payingRows() {
      return this.dues.rows.filter(row => row.amountCents > 0)
    },
    freeRows() {
      return this.dues.rows.filter(row => row.amountCents === 0)
    },
    selectedRows() {
      return this.payingRows.filter(row => this.isSelected(row))
    },
    summary() {
      return duesSummary(this.selectedRows)
    },
    totalCents() {
      return duesTotalCents(this.selectedRows)
    },
    // "jaanuar 2027"
    monthText() {
      return formatMonth(this.dues.date.slice(0, 7), 'long')
    },
    confirmText() {
      const text = this.summary + ', kokku ' + formatEuro(this.totalCents) + '. Nõuete kuupäev on ' + formatDate(this.dues.date)
        + ' ja tähtaeg ' + formatDate(this.dues.dueDate) + '.'
      return this.dues.alreadyAddedCount > 0
        ? 'Selle kuu (' + this.monthText + ') liikmemaks on selles linnas juba lisatud. Kes selle juba sai, võlgneb pärast seda kaks. ' + text : text
    }
  },
  methods: {
    loadDues() {
      const loadNumber = ++this.loadNumber
      this.isLoading = true
      return AdminDuesService.getDues(this.date)
        .then(response => {
          if (loadNumber === this.loadNumber) {
            this.dues = response.data
          }
        })
        .catch(error => {
          if (loadNumber === this.loadNumber) {
            this.dues = null
            this.pageError = getErrorMessageFor(error)
          }
        })
        .finally(() => {
          if (loadNumber === this.loadNumber) {
            this.isLoading = false
          }
        })
    },
    changeDate() {
      this.clearMessages()
      if (this.date === '') {
        this.date = currentMonth() + '-01'
      }
      this.loadDues()
    },
    addDues() {
      this.isAdding = true
      this.clearMessages()
      AdminDuesService.addDues({
        date: this.dues.date,
        rows: this.selectedRows.map(row => ({ memberId: row.memberId, amountCents: row.amountCents })),
        repeatConfirmed: this.dues.alreadyAddedCount > 0
      })
        .then(response => {
          const added = response.data
          this.successMessage = 'Lisatud ' + plural(added.addedCount, 'uus nõue', 'uut nõuet') + ', kokku ' + formatEuro(added.totalCents)
            + ' (allikas "' + added.source + '").'
          this.addedSource = added.source
          this.leftOutIds = []
          this.loadDues()
        })
        .catch(error => {
          this.pageError = getErrorMessageFor(error)
          // The list on the screen is old, or someone else added the fees meanwhile
          if (error.response && error.response.status === HTTP_CONFLICT) {
            this.loadDues()
          }
        })
        .finally(() => {
          this.isAdding = false
          this.isConfirmOpen = false
        })
    },
    toggleSettings() {
      this.isSettingsOpen = !this.isSettingsOpen
      this.settingsError = ''
      this.invalidSettings = []
      this.settingsForm = {
        dues: centsToEuroInput(this.dues.settings.duesCents),
        clubDues: centsToEuroInput(this.dues.settings.clubDuesCents)
      }
    },
    saveSettings() {
      this.invalidSettings = Object.keys(this.settingsForm).filter(field => !this.isValidAmount(this.settingsForm[field]))
      if (this.invalidSettings.length > 0) {
        this.settingsError = 'Sisesta summa eurodes, nt 15 või 15,50.'
        return
      }
      this.isSavingSettings = true
      this.settingsError = ''
      this.clearMessages()
      AdminDuesService.updateSettings({
        duesCents: parseEuroInput(this.settingsForm.dues),
        clubDuesCents: parseEuroInput(this.settingsForm.clubDues),
        version: this.dues.settings.version
      })
        .then(() => {
          this.isSettingsOpen = false
          this.successMessage = 'Summad salvestatud.'
          this.loadDues()
        })
        .catch(error => {
          if (error.response && error.response.status === HTTP_CONFLICT) {
            this.settingsError = 'Keegi muutis summasid või ühingu andmeid vahepeal. Vaata summad üle ja salvesta uuesti.'
            this.loadDues()
            return
          }
          this.settingsError = getErrorMessageFor(error)
        })
        .finally(() => this.isSavingSettings = false)
    },
    isSelected(row) {
      return !this.leftOutIds.includes(row.memberId)
    },
    toggle(row) {
      this.leftOutIds = this.isSelected(row) ? [...this.leftOutIds, row.memberId] : this.leftOutIds.filter(id => id !== row.memberId)
    },
    clearMessages() {
      this.pageError = ''
      this.successMessage = ''
      this.addedSource = ''
    },
    isValidAmount(text) {
      const cents = parseEuroInput(text)
      return cents !== null && cents > 0 && cents <= MAX_AMOUNT_CENTS
    },
    // The order of the list is by register name
    nameOf(row) {
      return row.registerName || row.memberName
    },
    reasonText(row) {
      return duesReasonText(row)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(date) {
      return formatDate(date)
    },
    plural(count, singular, pluralForm) {
      return plural(count, singular, pluralForm)
    }
  },
  beforeMount() {
    this.loadDues()
  }
}
</script>

<style scoped>
.intro {
  max-width: 860px;
}

.settings-form {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
}

.settings-form .field {
  flex: 1 1 200px;
}

.settings-form .input-compact {
  width: 100%;
}

.form-hint {
  flex-basis: 100%;
  font-size: 14px;
}

.form-buttons {
  flex-basis: 100%;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.dues-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.dues-card h2 {
  font-size: 19px;
}

.dues-card h3 {
  font-size: 16px;
}

.dues-header,
.dues-summary {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.date-field {
  min-width: 180px;
}

.date-field .input-compact {
  width: 100%;
}

.repeat-warning {
  padding: 10px 14px;
  border: 1px solid var(--color-accent);
  border-radius: 10px;
  font-weight: 600;
}

.summary-line {
  font-size: 19px;
  font-weight: 700;
}

.summary-note {
  font-size: 14px;
}

.btn-add {
  min-height: var(--touch-min);
  font-size: 17px;
}

.dues-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.dues-list--loading {
  opacity: 0.6;
}

.dues-row {
  min-height: var(--touch-min);
  padding: 8px 0;
  display: flex;
  align-items: center;
  gap: 12px;
  border-top: 1px solid var(--color-line);
}

.dues-row input {
  width: 22px;
  height: 22px;
  flex: none;
  accent-color: var(--color-primary);
}

.dues-row--left-out .dues-name,
.dues-row--left-out .dues-amount {
  color: var(--color-text-muted);
  text-decoration: line-through;
}

.dues-name {
  min-width: 0;
  flex: 1;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.dues-meta {
  display: block;
  font-size: 14px;
  font-weight: 400;
}

.dues-amount {
  font-weight: 700;
  white-space: nowrap;
}

.free-reason {
  font-size: 14px;
  text-align: right;
}

@media (max-width: 599px) {
  .btn-add,
  .date-field {
    width: 100%;
  }
}
</style>
