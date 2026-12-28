<template>
  <!-- Sent invoices, newest first. A FAILED one can be sent again with the same number. -->
  <ul class="invoice-list">
    <li v-for="invoice in invoices" :key="invoice.invoiceId" class="invoice-row">
      <div class="invoice-main">
        <span class="invoice-number">{{ invoice.number }}</span>
        <span class="invoice-text">
          <template v-if="showMember">{{ invoice.memberName }} · </template>{{ formatEuro(invoice.amountCents) }}
          <span class="text-muted"> · {{ invoice.emailTo }} · {{ formatDate(invoice.sentAt || invoice.createdAt) }}</span>
        </span>
        <StatusPill v-if="invoice.status === 'SENT'" label="Saadetud" tone="neutral" />
        <StatusPill v-else label="Ebaõnnestus" tone="danger" />
      </div>
      <div v-if="invoice.status === 'FAILED'" class="invoice-failed">
        <span class="text-muted failed-reason">{{ invoice.error }}</span>
        <button v-if="canEdit" type="button" class="btn btn-secondary btn-small" :disabled="resendingId === invoice.invoiceId"
                :aria-label="'Saada uuesti: arve ' + invoice.number" @click="resend(invoice)">Saada uuesti</button>
      </div>
      <p v-if="errorFor[invoice.invoiceId]" class="form-error resend-error" role="alert">{{ errorFor[invoice.invoiceId] }}</p>
    </li>
  </ul>
</template>

<script>
import AdminInvoiceService from '@/api-services/AdminInvoiceService'
import StatusPill from '@/components/common/StatusPill.vue'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro } from '@/utils/format'

export default {
  name: 'InvoiceList',
  components: { StatusPill },
  props: {
    invoices: {
      type: Array,
      required: true
    },
    showMember: {
      type: Boolean,
      default: true
    }
  },
  // The invoice after a resend (SENT, or FAILED with the new error)
  emits: ['event-updated'],
  data() {
    return {
      canEdit: canEdit('INVOICES'),
      resendingId: null,
      errorFor: {}
    }
  },
  methods: {
    // Goes to the member's current address: correct a wrong email on the member first
    resend(invoice) {
      this.resendingId = invoice.invoiceId
      this.errorFor = { ...this.errorFor, [invoice.invoiceId]: '' }
      AdminInvoiceService.resendInvoice(invoice.invoiceId)
        .then(response => this.$emit('event-updated', response.data))
        .catch(error => {
          const message = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error)
          this.errorFor = { ...this.errorFor, [invoice.invoiceId]: message }
        })
        .finally(() => this.resendingId = null)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    }
  }
}
</script>

<style scoped>
.invoice-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.invoice-row {
  padding: 10px 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-top: 1px solid var(--color-line);
}

.invoice-main,
.invoice-failed {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.invoice-number {
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.invoice-text {
  flex: 1 1 240px;
  min-width: 0;
  overflow-wrap: anywhere;
}

.failed-reason {
  flex: 1 1 240px;
  font-size: 14px;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}

.resend-error {
  font-size: 14px;
}
</style>
