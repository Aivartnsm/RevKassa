<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Liikmemaks</h1>
      <div class="page-actions">
        <router-link v-if="canViewInvoices" :to="{ name: 'admin-invoices' }" class="btn btn-secondary">Arved</router-link>
        <button v-if="canEdit" type="button" class="btn btn-primary btn-header" @click="openFeeForm">Muuda tasusid</button>
      </div>
    </div>
    <p class="text-muted intro">
      Tasu sõltub liikmetasemest. See võetakse saldolt iga kuu 1. kuupäeval kõigilt aktiivsetelt liikmetelt, kes pole
      vabastatud – summa vastavalt nende tasemele sel päeval (35€ klubi liikmetelt klubitasu). Vabastused ja klubi
      liikmed märgi liikmete lehel.
    </p>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <!-- New fees from a month on: one amount per active level -->
    <form v-if="isFormOpen" class="panel fee-form" novalidate @submit.prevent="saveFees">
      <div class="month-choice" role="group" aria-label="Alates">
        <span class="field-label">Alates</span>
        <button v-for="month in formMonths" :key="month" type="button" class="chip" :class="{ 'chip--active': form.validFrom === month }"
                :aria-pressed="form.validFrom === month" @click="form.validFrom = month">{{ formatMonth(month, 'long') }}</button>
      </div>
      <div class="fee-inputs">
        <label v-for="level in activeLevels" :key="level.levelId" class="field">
          {{ level.name }} (€)
          <input v-model="form.amounts[level.levelId]" class="input-compact" inputmode="decimal" placeholder="0,00"
                 :aria-invalid="invalidLevelIds.includes(level.levelId)">
        </label>
      </div>
      <p class="text-muted form-hint">
        Juba võetud kuud jäävad vana summaga. 0 € tähendab, et sellelt tasemelt tasu ei võeta.
      </p>
      <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>
      <div class="form-buttons">
        <button type="button" class="btn btn-secondary" @click="isFormOpen = false">Loobu</button>
        <button type="submit" class="btn btn-primary btn-header" :disabled="isSaving">Salvesta tasud</button>
      </div>
    </form>

    <div v-if="levels.length > 0" class="columns">
      <div class="left-column">
      <section class="card fee-card" aria-labelledby="current-title">
        <h2 id="current-title">Kuutasu taseme järgi</h2>
        <div v-for="level in levels" :key="level.levelId" class="fee-row">
          <span>
            <span class="level-name">{{ level.name }}</span>
            <span v-if="!level.active" class="text-muted"> (peidetud)</span>
            <span v-if="level.upcoming" class="upcoming">
              Alates {{ formatMonth(level.upcoming.validFrom, 'long') }}: {{ formatEuro(level.upcoming.amountCents) }}
            </span>
          </span>
          <span class="fee-amount" :class="{ 'text-muted': level.currentAmountCents === 0 }">
            {{ level.currentAmountCents === 0 ? 'tasuta' : formatEuro(level.currentAmountCents) }}
          </span>
        </div>

        <h3 class="history-title">Ajalugu</h3>
        <p v-if="history.length === 0" class="text-muted">Tasusid pole veel määratud.</p>
        <div v-for="row in history" :key="row.validFrom" class="history-row">
          <span class="history-month">
            alates {{ formatMonth(row.validFrom, 'long') }}
            <StatusPill v-if="row.isUpcoming" label="tulekul" tone="brand" />
          </span>
          <span class="text-muted history-summary">{{ summaryOf(row) }}</span>
        </div>
      </section>

      <ClubFeePanel />
      </div>

      <section class="card charges-card" aria-labelledby="charges-title">
        <h2 id="charges-title">Võetud tasud</h2>
        <div class="month-choice" role="group" aria-label="Kuu">
          <button v-for="month in chargeMonths" :key="month" type="button" class="chip" :class="{ 'chip--active': selectedMonth === month }"
                  :aria-pressed="selectedMonth === month" @click="selectMonth(month)">{{ formatMonth(month, 'long') }}</button>
        </div>
        <p v-if="charges" class="text-muted charges-summary">
          Võetud {{ charges.chargedCount }} · {{ formatEuro(charges.chargedTotalCents) }}
          <template v-if="charges.waivedCount > 0"> · tühistatud {{ charges.waivedCount }} · {{ formatEuro(charges.waivedTotalCents) }}</template>
        </p>
        <p v-if="chargesError" class="alert-danger" role="alert">{{ chargesError }}</p>
        <p v-if="charges && charges.charges.length === 0" class="text-muted">Sel kuul tasusid ei võetud.</p>
        <div v-for="charge in charges ? charges.charges : []" :key="charge.chargeId" class="charge-row">
          <div class="charge-main">
            <span class="charge-name">{{ charge.memberName }}</span>
            <span class="text-muted charge-level">{{ charge.clubFee ? '35€ klubi' : charge.levelName }}</span>
            <span class="charge-amount">{{ formatEuro(charge.amountCents) }}</span>
          </div>
          <div class="charge-status">
            <StatusPill v-if="charge.status === 'WAIVED'" label="Tühistatud" tone="muted" />
            <StatusPill v-else label="Võetud" tone="neutral" />
            <span v-if="charge.waiveNote" class="text-muted charge-note">{{ charge.waiveNote }} · {{ charge.waivedByName }}</span>
            <button v-if="canEdit && charge.status === 'CHARGED' && waivingId !== charge.chargeId" type="button"
                    class="btn btn-secondary btn-small" :aria-label="'Tühista tasu: ' + charge.memberName"
                    @click="startWaive(charge)">Tühista</button>
          </div>
          <div v-if="waivingId === charge.chargeId" class="waive-box">
            <label class="field">
              Põhjus (kohustuslik)
              <input v-model.trim="waiveNote" class="input-compact" maxlength="500" placeholder="nt terve kuu välismaal"
                     aria-describedby="waive-hint" :aria-invalid="waiveError !== ''">
              <span id="waive-hint" class="text-muted waive-hint">Liige näeb põhjust oma saldo ajaloos.</span>
            </label>
            <p v-if="waiveError" class="form-error" role="alert">{{ waiveError }}</p>
            <div class="form-buttons">
              <button type="button" class="btn btn-secondary" @click="waivingId = null">Loobu</button>
              <button type="button" class="btn btn-danger" @click="askWaive(charge)">Tühista ja tagasta</button>
            </div>
          </div>
        </div>
      </section>
    </div>

    <ConfirmModal v-if="chargeToWaive" title="Tühistada tasu?" :is-danger="true" :is-busy="isWaiving"
                  :text="chargeToWaive.memberName + ': ' + formatEuro(chargeToWaive.amountCents) + ' tagastatakse saldole. Tühistamine on lõplik.'"
                  confirm-label="Tühista" @event-confirm="waive" @event-cancel="chargeToWaive = null" />
  </main>
</template>

<script>
import AdminFeeService from '@/api-services/AdminFeeService'
import StatusPill from '@/components/common/StatusPill.vue'
import ClubFeePanel from '@/components/forms/ClubFeePanel.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import { canEdit, canView } from '@/utils/adminRights'
import { addMonths, currentMonth } from '@/utils/dateRanges'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { feeHistoryByMonth } from '@/utils/fees'
import { centsToEuroInput, formatEuro, formatMonth, parseEuroInput } from '@/utils/format'

const FEE_MONTH_PASSED = 139
const FEE_MONTH_ALREADY_CHARGED = 140
const FEE_ALREADY_WAIVED = 141
const MAX_FEE_CENTS = 1000000

export default {
  name: 'AdminFeesView',
  components: { ClubFeePanel, ConfirmModal, StatusPill },
  data() {
    const thisMonth = currentMonth()
    return {
      canEdit: canEdit('FEES'),
      canViewInvoices: canView('INVOICES'),
      thisMonth: thisMonth,
      levels: [],
      loadError: '',
      successMessage: '',
      isFormOpen: false,
      form: { validFrom: addMonths(thisMonth, 1), amounts: {} },
      isSaving: false,
      formError: '',
      invalidLevelIds: [],
      selectedMonth: thisMonth,
      charges: null,
      chargesError: '',
      waivingId: null,
      waiveNote: '',
      waiveError: '',
      chargeToWaive: null,
      isWaiving: false
    }
  },
  computed: {
    activeLevels() {
      return this.levels.filter(level => level.active)
    },
    history() {
      return feeHistoryByMonth(this.levels, this.thisMonth)
    },
    // The current month may still be possible (nobody charged yet); the server says if not (140)
    formMonths() {
      return [0, 1, 2, 3].map(offset => addMonths(this.thisMonth, offset))
    },
    chargeMonths() {
      return [-2, -1, 0].map(offset => addMonths(this.thisMonth, offset))
    }
  },
  methods: {
    loadFees() {
      AdminFeeService.getFees()
        .then(response => this.levels = response.data)
        .catch(error => this.loadError = getErrorMessageFor(error))
    },
    loadCharges() {
      this.chargesError = ''
      AdminFeeService.getCharges(this.selectedMonth)
        .then(response => this.charges = response.data)
        .catch(error => this.chargesError = getErrorMessageFor(error))
    },
    // Prefilled with what each level will pay from next month: the scheduled change if there is one
    openFeeForm() {
      this.isFormOpen = true
      this.successMessage = ''
      this.formError = ''
      this.invalidLevelIds = []
      this.form = {
        validFrom: addMonths(this.thisMonth, 1),
        amounts: Object.fromEntries(this.activeLevels.map(level =>
          [level.levelId, centsToEuroInput(level.upcoming ? level.upcoming.amountCents : level.currentAmountCents)]))
      }
    },
    saveFees() {
      this.invalidLevelIds = this.activeLevels
        .filter(level => !this.isValidFee(this.form.amounts[level.levelId]))
        .map(level => level.levelId)
      if (this.invalidLevelIds.length > 0) {
        this.formError = 'Sisesta iga taseme tasu eurodes, nt 23,40 (0 = tasu ei võeta).'
        return
      }
      this.isSaving = true
      this.formError = ''
      const fees = this.activeLevels.map(level => ({ levelId: level.levelId, amountCents: parseEuroInput(this.form.amounts[level.levelId]) }))
      AdminFeeService.setFees(this.form.validFrom, fees)
        .then(response => {
          this.levels = response.data
          this.successMessage = 'Tasud salvestatud alates ' + formatMonth(this.form.validFrom, 'long') + '.'
          this.isFormOpen = false
        })
        .catch(error => this.formError = this.feeErrorMessage(error))
        .finally(() => this.isSaving = false)
    },
    selectMonth(month) {
      this.selectedMonth = month
      this.waivingId = null
      this.loadCharges()
    },
    startWaive(charge) {
      this.waivingId = charge.chargeId
      this.waiveNote = ''
      this.waiveError = ''
    },
    // The note first, then a confirmation: a waiver cannot be taken back
    askWaive(charge) {
      if (this.waiveNote === '') {
        this.waiveError = 'Kirjuta põhjus.'
        return
      }
      this.chargeToWaive = charge
    },
    waive() {
      this.isWaiving = true
      const charge = this.chargeToWaive
      AdminFeeService.waiveCharge(charge.chargeId, this.waiveNote)
        .then(() => {
          this.successMessage = charge.memberName + ': tasu tühistatud, ' + formatEuro(charge.amountCents) + ' tagastati saldole.'
          this.waivingId = null
          this.loadCharges()
        })
        .catch(error => this.handleWaiveError(error))
        .finally(() => {
          this.isWaiving = false
          this.chargeToWaive = null
        })
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatMonth(yearMonth, style) {
      return formatMonth(yearMonth, style)
    },
    summaryOf(row) {
      return row.entries.map(entry => entry.name + ' ' + (entry.amountCents === 0 ? 'tasuta' : formatEuro(entry.amountCents))).join(' · ')
    },
    isValidFee(text) {
      const cents = parseEuroInput(text)
      return cents !== null && cents <= MAX_FEE_CENTS
    },
    feeErrorMessage(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      if (errorCode === FEE_MONTH_PASSED) {
        return 'Möödunud kuu tasusid ei saa muuta.'
      }
      if (errorCode === FEE_MONTH_ALREADY_CHARGED) {
        return 'Selle kuu tasu on sellelt tasemelt juba võetud, vali järgmine kuu.'
      }
      return error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
    },
    handleWaiveError(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      if (errorCode === FEE_ALREADY_WAIVED) {
        this.waiveError = 'Tasu on juba tühistatud.'
        this.waivingId = null
        this.chargesError = 'Tasu on juba tühistatud. Nimekiri on uuendatud.'
        this.loadCharges()
        return
      }
      this.waiveError = error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
    }
  },
  beforeMount() {
    this.loadFees()
    this.loadCharges()
  }
}
</script>

<style scoped>
.btn-header {
  min-height: var(--touch-min);
  font-size: 17px;
}

.intro {
  max-width: 860px;
}

.fee-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.month-choice {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.field-label {
  margin-right: 4px;
  font-weight: 600;
}

.chip {
  min-height: var(--touch-min);
  padding: 0 14px;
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

.fee-inputs {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.fee-inputs .field {
  flex: 1 1 150px;
}

.fee-inputs .input-compact {
  width: 100%;
}

.form-hint {
  font-size: 14px;
}

.form-buttons {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.columns {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.4fr);
  gap: 20px;
  align-items: start;
}

.left-column {
  display: flex;
  flex-direction: column;
  gap: 20px;
  min-width: 0;
}

.fee-card,
.charges-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.fee-card h2,
.charges-card h2 {
  font-size: 19px;
}

.fee-row,
.history-row {
  padding: 8px 0;
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 10px;
  border-top: 1px solid var(--color-line);
}

.level-name,
.fee-amount {
  font-weight: 600;
}

.upcoming {
  display: block;
  font-size: 14px;
  color: var(--color-accent);
}

.history-title {
  margin-top: 8px;
  font-size: 16px;
}

.history-row {
  flex-direction: column;
  gap: 2px;
}

.history-month {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.history-summary,
.charges-summary {
  font-size: 14px;
}

.charge-row {
  padding: 10px 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-top: 1px solid var(--color-line);
}

.charge-main,
.charge-status {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.charge-name {
  font-weight: 600;
}

.charge-level {
  font-size: 14px;
}

.charge-amount {
  margin-left: auto;
  font-weight: 700;
}

.charge-note {
  font-size: 14px;
}

.charge-status .btn-small {
  margin-left: auto;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}

.waive-box {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.waive-box .input-compact {
  width: 100%;
}

.waive-hint {
  font-size: 13px;
  font-weight: 400;
}

@media (max-width: 1023px) {
  .columns {
    grid-template-columns: 1fr;
  }
}
</style>
