<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Repart</h1>
    </div>
    <p class="text-muted intro">
      Jaga ühine kulu linnas elavate liikmete vahel. Koosta nimekiri, muuda seda vajaduse järgi ja lisa nõuetena. Enne lisamist ei salvestata midagi.
    </p>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>

    <section v-if="added.length > 0" class="card section" aria-labelledby="added-title">
      <h2 id="added-title">Äsja lisatud</h2>
      <p class="text-muted">Terve reparti saab siit tagasi võtta, kuni see leht on lahti. Hiljem saab nõudeid ühekaupa kustutada Nõuete lehel.</p>
      <ul class="added">
        <li v-for="entry in added" :key="entry.batchId">
          <span><strong>{{ entry.repart.description }}</strong> <span class="text-muted">{{ entry.text }}</span></span>
          <span class="added-buttons">
            <router-link :to="{ name: 'admin-claims', query: { search: searchOf(entry) } }" class="btn btn-secondary">Vaata nõudeid</router-link>
            <button type="button" class="btn btn-secondary" :disabled="isBusy" @click="takenBack = entry">Võta tagasi</button>
          </span>
        </li>
      </ul>
    </section>

    <form class="card section" aria-labelledby="form-title" novalidate @submit.prevent="askOrLoad">
      <h2 id="form-title">1. Mida jagatakse</h2>
      <div class="fields">
        <label class="field">
          Summa liikme kohta (€)
          <input v-model="form.amount" class="input-compact" inputmode="decimal" autocomplete="off" :aria-invalid="isFormChecked && !isAmountValid">
        </label>
        <label class="field description-field">
          Selgitus
          <input v-model="form.description" class="input-compact" autocomplete="off" :maxlength="maxDescriptionLength" placeholder="nt Jõulukommersi repart"
                 :aria-invalid="isFormChecked && form.description.trim() === ''">
        </label>
        <label class="field">
          Kuupäev
          <input v-model="form.date" class="input-compact" type="date" min="1990-01-01" max="2100-12-31" :aria-invalid="isFormChecked && form.date === ''">
        </label>
      </div>
      <p class="text-muted hint">30-klubi liige maksab 0 € ja lihtliige poole summast. Vilistlased, juhtsitud ja repardist vabastatud liikmed nimekirja ei tule.</p>
      <p v-if="isFormChecked && !formRepart" class="form-error" role="alert">Sisesta summa eurodes (nt 15 või 15,50), selgitus ja kuupäev.</p>
      <div class="buttons">
        <button type="submit" class="btn" :class="preview && !isFormChanged ? 'btn-secondary' : 'btn-primary'" :disabled="isBusy">
          {{ preview ? 'Koosta uuesti' : 'Koosta nimekiri' }}
        </button>
        <span v-if="isLoading" role="status">Koostan nimekirja…</span>
      </div>
    </form>

    <section v-if="preview" class="card section" aria-labelledby="list-title">
      <h2 id="list-title">2. Nimekiri ({{ rows.length }})</h2>
      <p v-if="preview.withoutResidenceCount > 0" class="notice">
        Selle linna liikmeid, kelle elukoht on märkimata: {{ preview.withoutResidenceCount }}. Neid nimekirjas pole: lisa nad allpool või märgi elukoht
        <router-link v-if="canViewMembers" :to="{ name: 'admin-members' }">Liikmete lehel</router-link><template v-else>Liikmete lehel</template>.
      </p>
      <p v-if="rows.length === 0" class="text-muted">Nimekirjas pole kedagi.</p>
      <RepartRows v-else :rows="rows" :is-editable="canEdit" :is-disabled="isBusy" @event-change="rows = $event" @event-companion="addCompanion" />

      <template v-if="canEdit">
        <h3>Lisa liige</h3>
        <p v-if="membersError" class="alert-danger" role="alert">{{ membersError }}</p>
        <MemberPicker v-else :members="members" :selected-ids="[]" :excluded-ids="rows.map(row => row.memberId)" single @event-change="addMember($event[0])" />
      </template>
    </section>

    <section v-if="preview && canEdit" class="card section" aria-labelledby="add-title">
      <h2 id="add-title">3. Lisa nõuded</h2>
      <p class="summary-line">{{ rows.length > 0 ? summary : 'Kedagi pole lisada' }}</p>
      <p class="text-muted">Kokku {{ formatEuro(totalCents) }} · kuupäev {{ formatDate(preview.date) }} · tähtaeg {{ formatDate(preview.dueDate) }}</p>
      <p v-if="isFormChanged" class="form-error">Muutsid ülal summat, selgitust või kuupäeva. Vajuta "Koosta uuesti" või pane vana väärtus tagasi.</p>
      <p v-else-if="invalidCount > 0" class="form-error">Paranda nimekirjas punasega märgitud lahtrid ({{ plural(invalidCount, 'rida', 'rida') }}).</p>
      <p v-else-if="rows.length > maxRows" class="form-error">Korraga saab lisada kuni {{ maxRows }} rida.</p>
      <div class="buttons">
        <button type="button" class="btn btn-primary" :disabled="!canAdd" @click="isAddConfirmOpen = true">Lisa nõuded</button>
      </div>
    </section>

    <ConfirmModal v-if="isReloadConfirmOpen" title="Koostada nimekiri uuesti?" text="Sinu muudatused nimekirjas lähevad kaotsi." confirm-label="Koosta uuesti" is-danger
                  @event-confirm="loadPreview" @event-cancel="isReloadConfirmOpen = false" />
    <ConfirmModal v-if="isAddConfirmOpen" title="Lisada repart?" :text="addConfirmText" :confirm-label="'Lisa ' + plural(rows.length, 'nõue', 'nõuet')" :is-busy="isAdding"
                  @event-confirm="addRepart" @event-cancel="isAddConfirmOpen = false" />
    <ConfirmModal v-if="takenBack" title="Võtta repart tagasi?" :text="takeBackText" confirm-label="Võta tagasi" is-danger :is-busy="isTakingBack"
                  @event-confirm="takeBack" @event-cancel="takenBack = null" />
  </main>
</template>

<script>
import AdminMemberService from '@/api-services/AdminMemberService'
import AdminRepartService from '@/api-services/AdminRepartService'
import MemberPicker from '@/components/forms/MemberPicker.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import RepartRows from '@/components/tables/RepartRows.vue'
import { canEdit, canView } from '@/utils/adminRights'
import { todayInTallinn } from '@/utils/dateRanges'
import { duesSummary, duesTotalCents } from '@/utils/dues'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { centsToEuroInput, formatDate, formatEuro, parseEuroInput, plural } from '@/utils/format'
import {
  invalidFields, isListChanged, isSameRepart, MAX_AMOUNT_CENTS, MAX_DESCRIPTION_LENGTH, repartFromForm, rowsFromPreview, toClaimRows, withCompanion, withMember
} from '@/utils/repart'

const HTTP_NOT_FOUND = 404
const ERROR_ALREADY_ADDED = 182
const MAX_ROWS = 1000

export default {
  name: 'AdminRepartsView',
  components: { ConfirmModal, MemberPicker, RepartRows },
  data() {
    return {
      canEdit: canEdit('CLAIMS'),
      canViewMembers: canView('MEMBERS'),
      form: { amount: '', description: '', date: todayInTallinn() },
      // Wrong fields turn red after the first try
      isFormChecked: false,
      // What the list was made with, and the list as it came; rows = as the treasurer has changed it
      repart: null,
      preview: null,
      rows: [],
      members: [],
      membersError: '',
      // Reparts added since the page was opened: { batchId, repart, preview, rows, text }, the newest first
      added: [],
      takenBack: null,
      isLoading: false,
      isAdding: false,
      isTakingBack: false,
      isReloadConfirmOpen: false,
      isAddConfirmOpen: false,
      successMessage: '',
      pageError: '',
      maxDescriptionLength: MAX_DESCRIPTION_LENGTH,
      maxRows: MAX_ROWS
    }
  },
  computed: {
    isBusy() {
      return this.isLoading || this.isAdding || this.isTakingBack
    },
    formRepart() {
      return repartFromForm(this.form)
    },
    isAmountValid() {
      const cents = parseEuroInput(this.form.amount)
      return cents !== null && cents > 0 && cents <= MAX_AMOUNT_CENTS
    },
    isFormChanged() {
      return !isSameRepart(this.formRepart, this.repart)
    },
    claimRows() {
      return toClaimRows(this.rows)
    },
    invalidCount() {
      return this.rows.filter(row => invalidFields(row).length > 0).length
    },
    canAdd() {
      return this.rows.length > 0 && this.rows.length <= MAX_ROWS && this.invalidCount === 0 && !this.isFormChanged && !this.isBusy
    },
    summary() {
      return duesSummary(this.claimRows)
    },
    totalCents() {
      return duesTotalCents(this.claimRows)
    },
    addConfirmText() {
      return this.summary + ', kokku ' + formatEuro(this.totalCents) + '. Nõuete kuupäev on ' + formatDate(this.preview.date) + ' ja tähtaeg '
        + formatDate(this.preview.dueDate) + '.'
    },
    takeBackText() {
      return 'Kõik reparti "' + this.takenBack.repart.description + '" nõuded kustutatakse, ka need, mida on vahepeal muudetud. Saldod muutuvad tagasi.'
    }
  },
  methods: {
    askOrLoad() {
      this.isFormChecked = true
      if (!this.formRepart) {
        return
      }
      if (this.preview && isListChanged(this.rows, this.preview)) {
        this.isReloadConfirmOpen = true
        return
      }
      this.loadPreview()
    },
    loadPreview() {
      const repart = this.formRepart
      this.isReloadConfirmOpen = false
      this.isLoading = true
      this.clearMessages()
      AdminRepartService.getPreview(repart.amountCents, repart.description, repart.date)
        .then(response => this.showList(repart, response.data, rowsFromPreview(response.data)))
        .catch(error => this.pageError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
      this.loadMembers()
    },
    // For adding someone who is not on the list
    loadMembers() {
      if (!this.canEdit || this.members.length > 0) {
        return
      }
      AdminMemberService.getMembers()
        .then(response => {
          this.members = response.data
          this.membersError = ''
        })
        .catch(error => this.membersError = getErrorMessageFor(error))
    },
    showList(repart, preview, rows) {
      this.repart = repart
      this.preview = preview
      this.rows = rows
    },
    addCompanion(key) {
      this.rows = withCompanion(this.rows, key, this.repart)
    },
    addMember(memberId) {
      this.rows = withMember(this.rows, this.members.find(member => member.memberId === memberId), this.repart)
    },
    addRepart() {
      this.isAdding = true
      this.clearMessages()
      AdminRepartService.addRepart({ batchId: this.preview.batchId, date: this.preview.date, rows: this.claimRows })
        .then(response => {
          const text = plural(response.data.addedCount, 'nõue', 'nõuet') + ', kokku ' + formatEuro(response.data.totalCents)
          this.successMessage = 'Repart lisatud: ' + text + '.'
          this.finishAdding('· ' + text)
        })
        .catch(error => {
          this.pageError = getErrorMessageFor(error)
          // The first answer got lost on the way: the claims are there, so they can also be taken back
          if (errorCodeOf(error) === ERROR_ALREADY_ADDED) {
            this.finishAdding('')
          }
        })
        .finally(() => {
          this.isAdding = false
          this.isAddConfirmOpen = false
        })
    },
    finishAdding(text) {
      // Its text is about the list, which is gone after this
      this.isAddConfirmOpen = false
      this.added = [{ batchId: this.preview.batchId, repart: this.repart, preview: this.preview, rows: this.rows, text: text }, ...this.added]
      this.showList(null, null, [])
      this.form = { amount: '', description: '', date: todayInTallinn() }
      this.isFormChecked = false
      window.scrollTo(0, 0)
    },
    takeBack() {
      const entry = this.takenBack
      this.isTakingBack = true
      this.clearMessages()
      AdminRepartService.deleteRepart(entry.batchId)
        .then(response => {
          this.successMessage = 'Repart võeti tagasi: kustutatud ' + plural(response.data.deletedCount, 'nõue', 'nõuet') + '.'
          this.forget(entry)
          this.reopen(entry)
        })
        .catch(error => {
          if (error.response && error.response.status === HTTP_NOT_FOUND) {
            this.pageError = 'Selle reparti nõuded on juba kustutatud.'
            this.forget(entry)
            return
          }
          this.pageError = getErrorMessageFor(error)
        })
        .finally(() => {
          this.isTakingBack = false
          this.takenBack = null
        })
    },
    forget(entry) {
      this.added = this.added.filter(other => other.batchId !== entry.batchId)
    },
    // Usually it was taken back to correct something, so the list comes back, unless another one is already being made
    reopen(entry) {
      if (this.preview !== null || this.form.amount !== '' || this.form.description !== '') {
        return
      }
      this.form = { amount: centsToEuroInput(entry.repart.amountCents), description: entry.repart.description, date: entry.repart.date }
      this.showList(entry.repart, entry.preview, entry.rows)
      this.successMessage += ' Nimekiri on all alles: paranda ja lisa uuesti.'
    },
    // As long as the search field there allows
    searchOf(entry) {
      return entry.repart.description.slice(0, 100).trim()
    },
    clearMessages() {
      this.successMessage = ''
      this.pageError = ''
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
  }
}

function errorCodeOf(error) {
  return error.response && error.response.data ? error.response.data.errorCode : null
}
</script>

<style scoped>
.intro {
  max-width: 860px;
}

.section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.section h2 {
  font-size: 19px;
}

.section h3 {
  font-size: 16px;
}

.fields {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
}

.field {
  flex: 1 1 180px;
}

.description-field {
  flex: 3 1 280px;
}

.field .input-compact {
  width: 100%;
}

.hint {
  font-size: 14px;
}

.notice {
  padding: 10px 14px;
  border: 1px solid var(--color-gold);
  border-radius: 10px;
}

.summary-line {
  font-size: 19px;
  font-weight: 700;
}

.buttons,
.added-buttons {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 14px;
}

.added {
  margin: 0;
  padding: 0;
  list-style: none;
}

.added li {
  padding: 8px 0;
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px 14px;
  border-top: 1px solid var(--color-line);
}
</style>
