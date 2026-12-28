<template>
  <!-- Bank transfer details with copy buttons, and "Maksin" to report the transfer. Card payments were dropped:
       members pay by ordinary bank transfer, an admin confirms it (F15). -->
  <section class="card payment-panel" :aria-labelledby="'payment-title-' + cityId">
    <h2 :id="'payment-title-' + cityId">Maksa või lisa raha{{ cityName ? ' · ' + cityName : '' }}</h2>
    <p class="text-muted hint">
      Tee pangaülekanne ühingu kontole ja teata siin. Admin kinnitab makse ja saldo uueneb. Ettemaks on ka lubatud.
    </p>

    <p v-if="isCityClosed" class="text-muted">See linn pole enam aktiivne ja siin pole sul midagi maksta.</p>
    <p v-else-if="isLoading" class="text-muted" role="status">Laen makseandmeid…</p>
    <p v-else-if="detailsError" class="alert-danger" role="alert">{{ detailsError }}</p>
    <dl v-else class="details">
      <div v-for="row in detailRows" :key="row.key" class="detail-row">
        <dt class="text-muted">{{ row.label }}</dt>
        <dd class="detail-value" :class="{ 'detail-value--iban': row.key === 'iban' }">{{ row.shown }}</dd>
        <dd class="detail-copy">
          <button type="button" class="btn btn-secondary copy-button" :aria-label="'Kopeeri ' + row.label.toLowerCase()"
                  @click="copy(row)">{{ copiedKey === row.key ? 'Kopeeritud' : 'Kopeeri' }}</button>
        </dd>
      </div>
    </dl>

    <button v-if="canReport && !isFormOpen" type="button" class="btn btn-secondary" @click="isFormOpen = true">Teata maksest</button>
    <form v-else-if="canReport" class="report-form" novalidate @submit.prevent="report">
      <h3>Kui oled üle kandnud</h3>
      <label class="field">
        Summa (€)
        <input v-model="amount" class="input" inputmode="decimal" placeholder="20,00" :aria-invalid="invalidField === 'amount'">
      </label>
      <label class="field">
        Selgitus (valikuline)
        <input v-model.trim="reference" class="input" maxlength="140" :placeholder="details.description || 'nt oktoober'">
      </label>
      <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
      <button type="submit" class="btn btn-primary" :disabled="isReporting">Maksin</button>
    </form>
  </section>
</template>

<script>
import PaymentService from '@/api-services/PaymentService'
import { copyText } from '@/utils/clipboard'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro, formatIban, parseEuroInput } from '@/utils/format'

const PAYMENT_DETAILS_NOT_SET = 131
const CITY_NOT_ACTIVE = 164
const COPIED_SHOWN_MS = 2000

export default {
  name: 'PaymentPanel',
  props: {
    // The city whose balance is paid: each has its own account
    cityId: {
      type: Number,
      required: true
    },
    // Only when the member has several cities: the panels are then told apart by name and start without the form
    cityName: {
      type: String,
      default: ''
    }
  },
  emits: ['event-reported'],
  data() {
    return {
      details: { recipient: '', iban: '', description: '' },
      isLoading: false,
      detailsError: '',
      isCityClosed: false,
      isFormOpen: this.cityName === '',
      copiedKey: '',
      copiedTimerId: null,
      amount: '',
      reference: '',
      isReporting: false,
      errorMessage: '',
      invalidField: ''
    }
  },
  computed: {
    canReport() {
      return !this.detailsError && !this.isCityClosed
    },
    // The IBAN is shown in groups of four but copied without spaces, as banks expect it
    detailRows() {
      return [
        { key: 'recipient', label: 'Saaja', shown: this.details.recipient, copied: this.details.recipient },
        { key: 'iban', label: 'IBAN', shown: formatIban(this.details.iban), copied: this.details.iban },
        { key: 'description', label: 'Selgitus', shown: this.details.description, copied: this.details.description }
      ]
    }
  },
  methods: {
    loadDetails() {
      this.isLoading = true
      PaymentService.getPaymentDetails(this.cityId)
        .then(response => this.details = response.data)
        .catch(error => this.handleDetailsError(error))
        .finally(() => this.isLoading = false)
    },
    copy(row) {
      copyText(row.copied).then(copied => {
        if (!copied) {
          return
        }
        clearTimeout(this.copiedTimerId)
        this.copiedKey = row.key
        this.copiedTimerId = setTimeout(() => this.copiedKey = '', COPIED_SHOWN_MS)
      })
    },
    report() {
      const amountCents = parseEuroInput(this.amount)
      if (amountCents === null || amountCents === 0) {
        this.invalidField = 'amount'
        this.errorMessage = 'Sisesta makstud summa eurodes, nt 20,00.'
        return
      }
      this.invalidField = ''
      this.errorMessage = ''
      this.isReporting = true
      PaymentService.reportPayment({ amountCents: amountCents, reference: this.reference === '' ? null : this.reference }, this.cityId)
        .then(response => {
          this.amount = ''
          this.reference = ''
          this.$emit('event-reported', response.data, 'Aitäh! Sinu makse ' + formatEuro(response.data.amountCents)
            + ' ootab admini kinnitust.')
        })
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isReporting = false)
    },
    handleDetailsError(error) {
      if (error.response && (error.response.data || {}).errorCode === CITY_NOT_ACTIVE) {
        this.isCityClosed = true
        return
      }
      this.detailsError = this.detailsMessageFor(error)
    },
    detailsMessageFor(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      if (errorCode === PAYMENT_DETAILS_NOT_SET) {
        return 'Makseandmed on veel seadistamata, küsi adminilt.'
      }
      return error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
    }
  },
  beforeMount() {
    this.loadDetails()
  },
  beforeUnmount() {
    clearTimeout(this.copiedTimerId)
  }
}
</script>

<style scoped>
.payment-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.payment-panel h2 {
  font-size: 21px;
}

.hint {
  font-size: 15px;
}

.details {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.detail-row {
  display: grid;
  grid-template-columns: 76px minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
}

.detail-row dt {
  font-size: 14px;
}

.detail-row dd {
  margin: 0;
}

.detail-value {
  font-weight: 600;
  overflow-wrap: anywhere;
}

.detail-value--iban {
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.3px;
}

.copy-button {
  min-width: 104px;
  padding: 0 12px;
  font-size: 15px;
}

.report-form {
  padding-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  border-top: 1px solid var(--color-line);
}

.report-form h3 {
  font-size: 17px;
}
</style>
