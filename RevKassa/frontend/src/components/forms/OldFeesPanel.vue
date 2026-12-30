<template>
  <!-- Monthly fees the app charged by itself until the treasurer's own list; they can still be waived -->
  <section v-if="months.length > 0" class="card charges-card" aria-labelledby="charges-title">
    <h2 id="charges-title">Varem automaatselt võetud tasud</h2>
    <div class="month-choice" role="group" aria-label="Kuu">
      <button v-for="month in months" :key="month" type="button" class="chip" :class="{ 'chip--active': selectedMonth === month }"
              :aria-pressed="selectedMonth === month" @click="selectMonth(month)">{{ formatMonth(month, 'long') }}</button>
    </div>
    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p class="text-muted charges-summary">
      Võetud {{ charges.chargedCount }} · {{ formatEuro(charges.chargedTotalCents) }}
      <template v-if="charges.waivedCount > 0"> · tühistatud {{ charges.waivedCount }} · {{ formatEuro(charges.waivedTotalCents) }}</template>
    </p>
    <p v-if="chargesError" class="alert-danger" role="alert">{{ chargesError }}</p>
    <div v-for="charge in charges.charges" :key="charge.chargeId" class="charge-row">
      <div class="charge-main">
        <span class="charge-name">{{ charge.memberName }}</span>
        <span class="text-muted charge-level">{{ charge.clubFee ? '30-klubi' : charge.levelName }}</span>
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

    <ConfirmModal v-if="chargeToWaive" title="Tühistada tasu?" :is-danger="true" :is-busy="isWaiving"
                  :text="chargeToWaive.memberName + ': ' + formatEuro(chargeToWaive.amountCents) + ' tagastatakse saldole. Tühistamine on lõplik.'"
                  confirm-label="Tühista" @event-confirm="waive" @event-cancel="chargeToWaive = null" />
  </section>
  <p v-else-if="chargesError" class="alert-danger" role="alert">{{ chargesError }}</p>
</template>

<script>
import AdminFeeService from '@/api-services/AdminFeeService'
import StatusPill from '@/components/common/StatusPill.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro, formatMonth } from '@/utils/format'

const FEE_ALREADY_WAIVED = 141

export default {
  name: 'OldFeesPanel',
  components: { ConfirmModal, StatusPill },
  emits: ['event-changed'],
  data() {
    return {
      canEdit: canEdit('FEES'),
      months: [],
      selectedMonth: null,
      charges: null,
      chargesError: '',
      successMessage: '',
      waivingId: null,
      waiveNote: '',
      waiveError: '',
      chargeToWaive: null,
      isWaiving: false
    }
  },
  methods: {
    // null = the newest month with fees
    loadCharges() {
      this.chargesError = ''
      AdminFeeService.getCharges(this.selectedMonth)
        .then(response => {
          this.charges = response.data
          this.months = response.data.months
          this.selectedMonth = response.data.month
        })
        .catch(error => this.chargesError = getErrorMessageFor(error))
    },
    selectMonth(month) {
      this.selectedMonth = month
      this.waivingId = null
      this.successMessage = ''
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
          this.successMessage = charge.memberName + ': tasu tühistatud.'
          this.waivingId = null
          this.loadCharges()
          this.$emit('event-changed')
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
    handleWaiveError(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      if (errorCode === FEE_ALREADY_WAIVED) {
        this.waivingId = null
        this.loadCharges()
        this.chargesError = 'Tasu on juba tühistatud. Nimekiri on uuendatud.'
        return
      }
      this.waiveError = error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
    }
  },
  beforeMount() {
    this.loadCharges()
  }
}
</script>

<style scoped>
.charges-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.charges-card h2 {
  font-size: 19px;
}

.month-choice {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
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

.form-buttons {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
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
</style>
