<template>
  <main class="admin-page payments-page">
    <div class="page-header">
      <h1>Kinnitamata maksed</h1>
      <div class="page-actions">
        <router-link :to="{ name: 'admin-organisation' }" class="btn btn-secondary">Ühingu andmed</router-link>
        <button v-if="canEdit" type="button" class="btn btn-primary btn-header" @click="openPaymentForm">Sisesta makse</button>
      </div>
    </div>
    <p class="text-muted">Võrdle iga makset enne kinnitamist pangaväljavõttega.</p>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>
    <p v-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>

    <!-- A payment the admin saw on the bank statement: confirmed at once -->
    <form v-if="isFormOpen" class="panel payment-form" novalidate @submit.prevent="createPayment">
      <div class="form-intro">
        <strong>Makse, mille admin kohe kinnitab</strong>
        <span class="text-muted">Nt ülekanne, mida nägid pangas enne, kui liige jõudis sellest teatada. Saldo uueneb kohe. Sularaha lisa Laekumiste lehel, kus saab valida allika.</span>
      </div>
      <label class="field field--member">
        Liige
        <select v-model="newPayment.memberId" class="input-compact" :aria-invalid="formInvalidField === 'member'">
          <option :value="null" disabled>Vali liige</option>
          <option v-for="member in activeMembers" :key="member.memberId" :value="member.memberId">{{ member.displayName }}</option>
        </select>
      </label>
      <label class="field field--amount">
        Summa (€)
        <input v-model="newPayment.amount" class="input-compact" inputmode="decimal" placeholder="20,00"
               :aria-invalid="formInvalidField === 'amount'">
      </label>
      <label class="field field--reference">
        Selgitus (valikuline)
        <input v-model.trim="newPayment.reference" class="input-compact" maxlength="140" placeholder="nt panga väljavõte 16.10">
      </label>
      <label class="field field--date">
        Laekus panka
        <input v-model="newPayment.receiptDate" class="input-compact" type="date" :max="today" :aria-invalid="formInvalidField === 'receiptDate'">
      </label>
      <p v-if="formError" class="form-error form-message" role="alert">{{ formError }}</p>
      <div class="form-buttons">
        <button type="button" class="btn btn-secondary" @click="isFormOpen = false">Loobu</button>
        <button type="submit" class="btn btn-primary btn-header" :disabled="isCreating">Salvesta kinnitatuna</button>
      </div>
    </form>

    <p v-if="isLoading && payments.length === 0" class="text-muted" role="status">Laen makseid…</p>
    <p v-else-if="payments.length === 0 && !loadError" class="card text-muted">Midagi ei oota. Kõik on tehtud.</p>

    <ul class="payment-list">
      <li v-for="payment in payments" :key="payment.paymentId" class="card payment-row">
        <div class="payment-text">
          <div class="payment-title">{{ payment.memberName }} · {{ formatEuro(payment.amountCents) }}</div>
          <div class="text-muted payment-meta">
            {{ methodLabel(payment.method) }} · teatatud {{ formatDate(payment.reportedAt) }}
            <template v-if="payment.reference"> · selgitus: {{ payment.reference }}</template>
          </div>
        </div>

        <div v-if="rejectingId === payment.paymentId" class="reject-box">
          <label class="field">
            Põhjus (valikuline, liige näeb seda)
            <input v-model.trim="rejectNote" class="input-compact" maxlength="500" placeholder="nt laekumist pangas ei leitud">
          </label>
          <div class="row-buttons">
            <button type="button" class="btn btn-secondary" @click="rejectingId = null">Loobu</button>
            <button type="button" class="btn btn-danger" :disabled="decidingId === payment.paymentId" @click="reject(payment)">Lükka tagasi</button>
          </div>
        </div>
        <div v-else-if="canEdit" class="row-buttons">
          <label class="field field--date">
            Laekus panka
            <input class="input-compact" type="date" :max="today" :value="receiptDateOf(payment)" :disabled="decidingId !== null"
                   :aria-label="'Laekus panka: ' + payment.memberName" :aria-invalid="invalidDateId === payment.paymentId"
                   @input="receiptDates[payment.paymentId] = $event.target.value">
          </label>
          <button type="button" class="btn btn-secondary" :disabled="decidingId !== null" @click="startReject(payment)">Lükka tagasi</button>
          <button type="button" class="btn btn-primary btn-confirm" :disabled="decidingId !== null" @click="confirm(payment)">Kinnita</button>
        </div>
      </li>
    </ul>

    <section v-if="decided.length > 0" aria-labelledby="decided-title">
      <h2 id="decided-title" class="decided-title">Just otsustatud</h2>
      <ul class="decided-list">
        <li v-for="line in decided" :key="line" class="text-muted">{{ line }}</li>
      </ul>
    </section>
  </main>
</template>

<script>
import AdminMemberService from '@/api-services/AdminMemberService'
import AdminPaymentService from '@/api-services/AdminPaymentService'
import { canEdit } from '@/utils/adminRights'
import { receiptDateProblem } from '@/utils/claims'
import { todayInTallinn } from '@/utils/dateRanges'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { PAYMENTS_CHANGED_EVENT } from '@/utils/events'
import { formatDate, formatEuro, parseEuroInput } from '@/utils/format'

const PAYMENT_ALREADY_DECIDED = 132
const PAYMENT_METHODS = { BANK_TRANSFER: 'Pangaülekanne', CARD: 'Kaart' }

export default {
  name: 'AdminPaymentsView',
  data() {
    return {
      canEdit: canEdit('PAYMENTS'),
      payments: [],
      members: [],
      isLoading: false,
      // Loading the list failed; pageError is for a single action (e.g. another admin was first)
      loadError: '',
      pageError: '',
      successMessage: '',
      decided: [],
      decidingId: null,
      rejectingId: null,
      rejectNote: '',
      today: todayInTallinn(),
      // The dates the admin changed, by payment id; the others arrived today
      receiptDates: {},
      invalidDateId: null,
      isFormOpen: false,
      newPayment: { memberId: null, amount: '', reference: '', receiptDate: '' },
      isCreating: false,
      formError: '',
      formInvalidField: ''
    }
  },
  computed: {
    activeMembers() {
      return this.members.filter(member => member.active)
    }
  },
  methods: {
    loadPayments() {
      this.isLoading = true
      this.loadError = ''
      return AdminPaymentService.getPayments('PENDING')
        .then(response => this.payments = response.data)
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    receiptDateOf(payment) {
      return this.receiptDates[payment.paymentId] ?? this.today
    },
    // An unchanged date is left to the server, so a page open over midnight does not send yesterday
    confirm(payment) {
      const receiptDate = this.receiptDates[payment.paymentId] ?? null
      this.pageError = receiptDate === null ? '' : receiptDateProblem(receiptDate)
      this.invalidDateId = this.pageError === '' ? null : payment.paymentId
      if (this.pageError !== '') {
        return
      }
      this.decide(payment, AdminPaymentService.confirmPayment(payment.paymentId, receiptDate), 'kinnitatud')
    },
    startReject(payment) {
      this.rejectingId = payment.paymentId
      this.rejectNote = ''
    },
    reject(payment) {
      const note = this.rejectNote === '' ? null : this.rejectNote
      this.decide(payment, AdminPaymentService.rejectPayment(payment.paymentId, note), 'tagasi lükatud')
    },
    openPaymentForm() {
      this.isFormOpen = true
      this.newPayment = { memberId: null, amount: '', reference: '', receiptDate: todayInTallinn() }
      this.formError = ''
      this.formInvalidField = ''
      if (this.members.length === 0) {
        AdminMemberService.getMembers()
          .then(response => this.members = response.data)
          .catch(error => this.formError = getErrorMessageFor(error))
      }
    },
    createPayment() {
      const amountCents = parseEuroInput(this.newPayment.amount)
      const dateProblem = receiptDateProblem(this.newPayment.receiptDate)
      if (this.newPayment.memberId === null) {
        this.formInvalidField = 'member'
      } else if (amountCents === null || amountCents === 0) {
        this.formInvalidField = 'amount'
      } else {
        this.formInvalidField = dateProblem === '' ? '' : 'receiptDate'
      }
      this.formError = { member: 'Vali liige.', amount: 'Sisesta summa eurodes, nt 20,00.', receiptDate: dateProblem, '': '' }[this.formInvalidField]
      if (this.formError !== '') {
        return
      }
      this.isCreating = true
      const reference = this.newPayment.reference === '' ? null : this.newPayment.reference
      AdminPaymentService.createPayment({ memberId: this.newPayment.memberId, amountCents: amountCents, reference: reference, receiptDate: this.newPayment.receiptDate })
        .then(response => {
          this.successMessage = 'Makse sisestatud ja kinnitatud: ' + response.data.memberName + ' · '
            + formatEuro(response.data.amountCents) + '. Saldo uuenes.'
          this.isFormOpen = false
        })
        .catch(error => this.formError = this.messageFor(error))
        .finally(() => this.isCreating = false)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    },
    methodLabel(method) {
      return PAYMENT_METHODS[method] || method
    },
    // Another admin may have decided first (132): the list is loaded again
    decide(payment, request, result) {
      this.decidingId = payment.paymentId
      this.successMessage = ''
      this.pageError = ''
      request
        .then(() => {
          this.payments = this.payments.filter(other => other.paymentId !== payment.paymentId)
          this.decided = [payment.memberName + ' · ' + formatEuro(payment.amountCents) + ' – ' + result, ...this.decided]
          this.rejectingId = null
          window.dispatchEvent(new Event(PAYMENTS_CHANGED_EVENT))
        })
        .catch(error => this.handleDecideError(error))
        .finally(() => this.decidingId = null)
    },
    handleDecideError(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      if (errorCode === PAYMENT_ALREADY_DECIDED) {
        this.pageError = 'Makse on juba otsustatud (teine admin jõudis ette). Nimekiri on uuendatud.'
        this.rejectingId = null
        this.loadPayments()
        window.dispatchEvent(new Event(PAYMENTS_CHANGED_EVENT))
        return
      }
      this.pageError = this.messageFor(error)
    },
    messageFor(error) {
      return error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error)
    }
  },
  beforeMount() {
    this.loadPayments()
  }
}
</script>

<style scoped>
.payments-page {
  max-width: 960px;
}

.btn-header {
  min-height: var(--touch-min);
  font-size: 17px;
}

.payment-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px;
}

.form-intro {
  flex: 1 1 100%;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.field .input-compact {
  width: 100%;
}

.field--member {
  flex: 2 1 220px;
}

.field--amount {
  flex: 0 1 140px;
}

.field--date {
  flex: 0 1 170px;
}

.field--reference {
  flex: 3 1 240px;
}

.form-message {
  flex: 1 1 100%;
}

.form-buttons {
  flex: 1 1 100%;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.payment-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.payment-row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.payment-text {
  flex: 1 1 280px;
  min-width: 0;
}

.payment-title {
  font-size: 18px;
  font-weight: 700;
}

.payment-meta {
  font-size: 15px;
  overflow-wrap: anywhere;
}

.row-buttons {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 8px;
}

/* A fixed width, so that the buttons stay on the same line */
.row-buttons .field--date {
  flex: 0 0 auto;
  width: 160px;
}

.btn-confirm {
  min-height: var(--touch-min);
  padding: 0 22px;
  font-size: 17px;
}

.reject-box {
  flex: 1 1 100%;
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 10px;
}

.reject-box .field {
  flex: 1 1 260px;
}

.decided-title {
  margin-bottom: 6px;
  font-size: 18px;
}

.decided-list {
  margin: 0;
  padding-left: 20px;
}

@media (max-width: 767px) {
  .field--member,
  .field--amount,
  .field--reference {
    flex: 1 1 100%;
  }

  .row-buttons,
  .form-buttons {
    flex: 1 1 100%;
  }

  .row-buttons .btn,
  .form-buttons .btn {
    flex: 1 1 0;
  }
}
</style>
