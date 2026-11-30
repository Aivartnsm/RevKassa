<template>
  <main class="account-page">
    <!-- Tablet: balance and settings on the left, pending payments and history on the right -->
    <div class="account-column">
      <section class="balance-card" :class="'balance-card--' + balanceTone" aria-label="Saldo">
        <div class="balance-heading">{{ balanceHeading }}</div>
        <div class="balance-amount">{{ formatEuro(Math.abs(balanceCents)) }}</div>
        <div class="text-muted balance-note">Sisaldab oste (ka külalistele), liikmemaksu ja ürituste tasusid.</div>
      </section>

      <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>

      <PaymentPanel @event-reported="addPendingPayment" />

      <ChangePinForm v-if="openForm === 'pin'" @event-changed="showChanged('PIN-kood muudetud. Järgmisel korral logi sisse uue koodiga.')"
                     @event-cancel="openForm = ''" />
      <button v-else type="button" class="btn btn-secondary" @click="openChangeForm('pin')">Muuda PIN-koodi</button>

      <ChangePasswordForm v-if="openForm === 'password'" @event-changed="showChanged('Parool muudetud.')"
                          @event-cancel="openForm = ''" />
      <button v-else type="button" class="btn btn-secondary" @click="openChangeForm('password')">Muuda parooli</button>
    </div>

    <div class="account-column">
      <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

      <section v-if="pendingPayments.length > 0" class="card pending" aria-labelledby="pending-title">
        <h2 id="pending-title">Ootab kinnitust</h2>
        <div v-for="payment in pendingPayments" :key="payment.paymentId" class="pending-row">
          <span>
            <span class="pending-method">{{ methodLabel(payment.method) }}</span>
            <span class="text-muted"> · {{ formatDate(payment.reportedAt, 'short') }}</span>
          </span>
          <span class="pending-amount">{{ formatEuro(payment.amountCents) }}</span>
        </div>
        <p class="text-muted pending-note">Saldo uueneb, kui admin makse kinnitab.</p>
      </section>

      <section v-if="rejectedPayments.length > 0" class="card rejected" aria-labelledby="rejected-title">
        <h2 id="rejected-title">Tagasi lükatud</h2>
        <div v-for="payment in rejectedPayments" :key="payment.paymentId" class="rejected-row">
          <div class="pending-row">
            <span>
              <span class="pending-method">{{ methodLabel(payment.method) }}</span>
              <span class="text-muted"> · {{ formatDate(payment.reportedAt, 'short') }}</span>
            </span>
            <span class="pending-amount">{{ formatEuro(payment.amountCents) }}</span>
          </div>
          <p class="text-muted rejected-note">{{ payment.decisionNote ? 'Põhjus: ' + payment.decisionNote : 'Admin ei lisanud põhjust.' }}</p>
        </div>
        <p class="text-muted pending-note">Kui maksid, aga makse lükati tagasi, võta adminiga ühendust.</p>
      </section>

      <section class="history" aria-labelledby="history-title">
        <h2 id="history-title">Ajalugu</h2>
        <p v-if="isLoading && entries.length === 0" class="text-muted" role="status">Laen…</p>
        <p v-else-if="entries.length === 0 && !loadError" class="text-muted">Kandeid veel pole.</p>
        <ul class="history-list">
          <li v-for="entry in entries" :key="entry.entryId" class="history-row">
            <div class="history-text">
              <div class="history-description">{{ entry.description }}</div>
              <div class="text-muted history-date">{{ formatDate(entry.createdAt, 'dateTime') }}</div>
            </div>
            <div class="history-amount" :class="{ 'text-prepaid': entry.amountCents > 0 }">{{ signedEuro(entry.amountCents) }}</div>
          </li>
        </ul>
        <button v-if="hasMore" type="button" class="btn btn-secondary" :disabled="isLoading" @click="loadMoreEntries">Laadi veel</button>
        <p v-else-if="entries.length > 0" class="text-muted no-more">Vanemaid kandeid pole.</p>
      </section>
    </div>
  </main>
</template>

<script>
import MeService from '@/api-services/MeService'
import PaymentService from '@/api-services/PaymentService'
import PaymentPanel from '@/components/common/PaymentPanel.vue'
import ChangePasswordForm from '@/components/forms/ChangePasswordForm.vue'
import ChangePinForm from '@/components/forms/ChangePinForm.vue'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro } from '@/utils/format'
import { getSession, saveSession, SESSION_CHANGED_EVENT } from '@/utils/session'

const PAYMENT_METHODS = { BANK_TRANSFER: 'Pangaülekanne', CARD: 'Kaart' }
// Only the latest rejections are relevant to the member; older ones are in the admin's history
const REJECTED_SHOWN = 3

export default {
  name: 'AccountView',
  components: { ChangePasswordForm, ChangePinForm, PaymentPanel },
  data() {
    return {
      balanceCents: 0,
      pendingPayments: [],
      rejectedPayments: [],
      entries: [],
      page: 0,
      hasMore: false,
      isLoading: false,
      loadError: '',
      // '', 'pin' or 'password'
      openForm: '',
      successMessage: ''
    }
  },
  computed: {
    balanceTone() {
      if (this.balanceCents < 0) {
        return 'debt'
      }
      return this.balanceCents > 0 ? 'prepaid' : 'zero'
    },
    balanceHeading() {
      return { debt: 'Sinu võlg', prepaid: 'Sinu ettemaks', zero: 'Saldo' }[this.balanceTone]
    }
  },
  methods: {
    // A fresh balance, the pending payments and the first page of history together
    load() {
      this.isLoading = true
      this.loadError = ''
      Promise.all([MeService.getMe(), PaymentService.getMyPayments('PENDING'), PaymentService.getMyPayments('REJECTED'),
        MeService.getEntries(0)])
        .then(([me, pending, rejected, entries]) => {
          saveSession(me.data)
          this.pendingPayments = pending.data
          this.rejectedPayments = rejected.data.slice(0, REJECTED_SHOWN)
          this.setEntries(entries.data, false)
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    loadMoreEntries() {
      this.isLoading = true
      MeService.getEntries(this.page + 1)
        .then(response => this.setEntries(response.data, true))
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    openChangeForm(form) {
      this.openForm = form
      this.successMessage = ''
    },
    addPendingPayment(payment, message) {
      this.pendingPayments = [payment, ...this.pendingPayments]
      this.successMessage = message
    },
    showChanged(message) {
      this.openForm = ''
      this.successMessage = message
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(value, style) {
      return formatDate(value, style)
    },
    // Money in is shown with a plus; formatEuro already writes the minus for money out
    signedEuro(cents) {
      return cents > 0 ? '+' + formatEuro(cents) : formatEuro(cents)
    },
    methodLabel(method) {
      return PAYMENT_METHODS[method] || method
    },
    setEntries(entryPage, append) {
      this.entries = append ? [...this.entries, ...entryPage.entries] : entryPage.entries
      this.page = entryPage.page
      this.hasMore = entryPage.hasMore
    },
    refreshBalance() {
      const session = getSession()
      this.balanceCents = session ? session.balanceCents : 0
    }
  },
  beforeMount() {
    this.refreshBalance()
    window.addEventListener(SESSION_CHANGED_EVENT, this.refreshBalance)
    this.load()
  },
  beforeUnmount() {
    window.removeEventListener(SESSION_CHANGED_EVENT, this.refreshBalance)
  }
}
</script>

<style scoped>
/* Phone first: one column */
.account-page {
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.account-column {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.balance-card {
  padding: 18px;
  border-radius: 16px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
}

.balance-card--debt {
  border-color: var(--color-debt);
}

.balance-card--prepaid {
  border-color: var(--color-accent);
}

.balance-heading {
  font-weight: 600;
  color: var(--color-text-muted);
}

.balance-amount {
  font-family: var(--font-display);
  font-size: 44px;
  font-weight: 700;
  line-height: 1.1;
}

.balance-card--debt .balance-amount {
  color: var(--color-debt);
}

.balance-card--prepaid .balance-amount {
  color: var(--color-prepaid);
}

.balance-note {
  margin-top: 4px;
  font-size: 14px;
}

h2 {
  font-size: 21px;
}

.pending {
  display: flex;
  flex-direction: column;
  gap: 8px;
  border-color: var(--color-gold);
}

.pending-row {
  display: flex;
  justify-content: space-between;
  gap: 10px;
}

.pending-method,
.pending-amount {
  font-weight: 600;
}

.pending-note {
  font-size: 14px;
}

.rejected {
  display: flex;
  flex-direction: column;
  gap: 10px;
  border-color: var(--color-debt);
}

.rejected-note {
  font-size: 14px;
}

.history {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.history-list {
  margin: 0;
  padding: 0;
  list-style: none;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
}

.history-list:empty {
  display: none;
}

.history-row {
  padding: 12px 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  border-bottom: 1px solid var(--color-line);
}

.history-row:last-child {
  border-bottom: 0;
}

.history-text {
  min-width: 0;
}

.history-description {
  font-weight: 600;
}

.history-date {
  font-size: 14px;
}

.history-amount {
  flex: 0 0 auto;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.no-more {
  text-align: center;
  font-size: 14px;
}

/* Bar tablet: two columns */
@media (min-width: 1024px) {
  .account-page {
    padding: 20px 24px;
    display: grid;
    grid-template-columns: minmax(0, 5fr) minmax(0, 7fr);
    align-items: start;
    gap: 24px;
  }
}
</style>
