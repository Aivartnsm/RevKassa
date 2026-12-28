<template>
  <!-- "35€ klubi": its monthly fee and changing it from a month on -->
  <section class="card club-card" aria-labelledby="club-title">
    <div class="club-header">
      <h2 id="club-title">35€ klubi</h2>
      <button v-if="canEdit && club && !isFormOpen" type="button" class="btn btn-secondary btn-small" @click="openForm">Muuda klubitasu</button>
    </div>
    <p class="text-muted hint">
      Klubi liige maksab taseme kuutasu asemel klubitasu ja ürituste osalustasu on talle 0 €. Klubi liikmed märgi
      liikme andmetes.
    </p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <template v-if="club">
      <div class="club-row">
        <span>
          <span class="club-members">{{ plural(club.memberCount, 'aktiivne liige', 'aktiivset liiget') }}</span>
          <span v-if="club.upcoming" class="upcoming">
            Alates {{ formatMonth(club.upcoming.validFrom, 'long') }}: {{ formatEuro(club.upcoming.amountCents) }}
          </span>
        </span>
        <span class="club-amount">{{ formatEuro(club.currentAmountCents) }} kuus</span>
      </div>

      <form v-if="isFormOpen" class="club-form" novalidate @submit.prevent="save">
        <div class="month-choice" role="group" aria-label="Klubitasu alates">
          <span class="field-label">Alates</span>
          <button v-for="month in months" :key="month" type="button" class="chip" :class="{ 'chip--active': form.validFrom === month }"
                  :aria-pressed="form.validFrom === month" @click="form.validFrom = month">{{ formatMonth(month, 'long') }}</button>
        </div>
        <label class="field">
          Klubitasu (€)
          <input v-model="form.amount" class="input-compact" inputmode="decimal" placeholder="35,00" :aria-invalid="formError !== ''">
        </label>
        <div class="form-buttons">
          <button type="button" class="btn btn-secondary" @click="isFormOpen = false">Loobu</button>
          <button type="submit" class="btn btn-primary" :disabled="isSaving">Salvesta klubitasu</button>
        </div>
      </form>
      <p v-if="formError" class="form-error" role="alert">{{ formError }}</p>
      <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    </template>
  </section>
</template>

<script>
import AdminFeeService from '@/api-services/AdminFeeService'
import { canEdit } from '@/utils/adminRights'
import { addMonths, currentMonth } from '@/utils/dateRanges'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { centsToEuroInput, formatEuro, formatMonth, parseEuroInput, plural } from '@/utils/format'

const FEE_MONTH_PASSED = 139
const FEE_MONTH_ALREADY_CHARGED = 140
const MAX_FEE_CENTS = 1000000

export default {
  name: 'ClubFeePanel',
  data() {
    const thisMonth = currentMonth()
    return {
      canEdit: canEdit('FEES'),
      club: null,
      loadError: '',
      isFormOpen: false,
      // The current month may still be possible (nobody charged yet); the server says if not (140)
      months: [0, 1, 2, 3].map(offset => addMonths(thisMonth, offset)),
      form: { validFrom: addMonths(thisMonth, 1), amount: '' },
      isSaving: false,
      formError: '',
      successMessage: ''
    }
  },
  methods: {
    load() {
      AdminFeeService.getClubFee()
        .then(response => this.club = response.data)
        .catch(error => this.loadError = getErrorMessageFor(error))
    },
    // Prefilled with what the club will pay from next month
    openForm() {
      const amountCents = this.club.upcoming ? this.club.upcoming.amountCents : this.club.currentAmountCents
      this.form = { validFrom: this.months[1], amount: centsToEuroInput(amountCents) }
      this.formError = ''
      this.successMessage = ''
      this.isFormOpen = true
    },
    save() {
      const amountCents = parseEuroInput(this.form.amount)
      if (amountCents === null || amountCents > MAX_FEE_CENTS) {
        this.formError = 'Sisesta klubitasu eurodes, nt 35,00.'
        return
      }
      this.isSaving = true
      this.formError = ''
      AdminFeeService.setClubFee(this.form.validFrom, amountCents)
        .then(response => {
          this.club = response.data
          this.successMessage = 'Klubitasu ' + formatEuro(amountCents) + ' alates ' + formatMonth(this.form.validFrom, 'long') + '.'
          this.isFormOpen = false
        })
        .catch(error => this.formError = this.errorMessageOf(error))
        .finally(() => this.isSaving = false)
    },
    errorMessageOf(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      if (errorCode === FEE_MONTH_PASSED) {
        return 'Möödunud kuu tasu ei saa muuta.'
      }
      if (errorCode === FEE_MONTH_ALREADY_CHARGED) {
        return 'Selle kuu klubitasu on juba võetud. Vali järgmine kuu.'
      }
      return error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatMonth(yearMonth, style) {
      return formatMonth(yearMonth, style)
    },
    plural(count, singular, pluralForm) {
      return plural(count, singular, pluralForm)
    }
  },
  beforeMount() {
    this.load()
  }
}
</script>

<style scoped>
.club-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.club-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}

.club-header h2 {
  font-size: 19px;
}

.hint {
  font-size: 14px;
}

.club-row {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 10px;
}

.club-members {
  font-weight: 600;
}

.upcoming {
  display: block;
  color: var(--color-gold);
  font-size: 14px;
}

.club-amount {
  font-family: var(--font-display);
  font-size: 24px;
  font-weight: 700;
  white-space: nowrap;
}

.club-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.month-choice {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.field-label {
  font-weight: 600;
  margin-right: 4px;
}

.chip {
  min-height: 40px;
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

.field {
  max-width: 220px;
}

.field .input-compact {
  width: 100%;
}

.form-buttons {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
