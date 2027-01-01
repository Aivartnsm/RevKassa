<template>
  <RecordsTable :rows="receipts" id-field="receiptId" :columns="columns" :sort="sort" :descending="descending" :can-edit="canEdit" :editing-id="editingId"
                :cell-class="cellClass" :describe="describe" @event-sort="$emit('event-sort', $event)" @event-edit="$emit('event-edit', $event)"
                @event-delete="$emit('event-delete', $event)">
    <template #cell="{ column, row }">
      <StatusPill v-if="column === 'status'" :label="statusOf(row).label" :tone="statusOf(row).tone" />
      <template v-else>{{ cellText(column, row) }}</template>
      <span v-if="column === 'description' && row.note" class="text-muted note">{{ row.note }}</span>
    </template>
    <template #card="{ row }">
      <div class="card-line">
        <strong :class="{ 'text-muted': !row.memberId }">{{ nameOf(row) }}</strong>
        <strong class="amount" :class="{ 'text-debt': row.amountCents < 0 }">{{ formatEuro(row.amountCents) }}</strong>
      </div>
      <div v-if="row.description || row.note">{{ row.description }}<span v-if="row.note" class="text-muted note">{{ row.note }}</span></div>
      <div class="card-line">
        <StatusPill :label="statusOf(row).label" :tone="statusOf(row).tone" />
        <span v-if="row.unusedCents > 0">Ettemaks {{ formatEuro(row.unusedCents) }}</span>
      </div>
      <div class="text-muted card-meta">
        {{ formatDate(row.receiptDate) }}
        <template v-if="row.source"> · {{ row.source }}</template>
        <template v-if="row.transactionType"> · {{ row.transactionType }}</template>
      </div>
    </template>
    <template #edit="{ row }"><slot name="edit" :receipt="row" /></template>
  </RecordsTable>
</template>

<script>
import StatusPill from '@/components/common/StatusPill.vue'
import RecordsTable from '@/components/tables/RecordsTable.vue'
import { formatDate, formatEuro } from '@/utils/format'
import { payerName, RECEIPT_COLUMNS, RECEIPT_STATUSES } from '@/utils/receipts'

export default {
  name: 'ReceiptsList',
  components: { RecordsTable, StatusPill },
  props: {
    receipts: {
      type: Array,
      required: true
    },
    sort: {
      type: String,
      default: ''
    },
    descending: {
      type: Boolean,
      default: false
    },
    canEdit: {
      type: Boolean,
      default: false
    },
    // The receipt whose form (slot "edit") is open under its row
    editingId: {
      type: Number,
      default: null
    }
  },
  emits: ['event-sort', 'event-edit', 'event-delete'],
  data() {
    return {
      columns: RECEIPT_COLUMNS
    }
  },
  methods: {
    cellText(name, receipt) {
      switch (name) {
        case 'member':
          return payerName(receipt)
        case 'amount':
          return formatEuro(receipt.amountCents)
        // Unknown payers are not one payer: no running total
        case 'running':
          return receipt.runningCents === null ? '' : formatEuro(receipt.runningCents)
        case 'unused':
          return formatEuro(receipt.unusedCents)
        case 'receiptDate':
          return formatDate(receipt.receiptDate)
        default:
          return receipt[name]
      }
    },
    cellClass(name, receipt) {
      return {
        nowrap: name === 'receiptDate',
        'member-cell': name === 'member',
        'text-muted': name === 'member' && !receipt.memberId,
        'text-cell': name === 'description',
        'text-debt': name === 'amount' && receipt.amountCents < 0
      }
    },
    describe(receipt) {
      return payerName(receipt) + ', ' + formatEuro(receipt.amountCents) + ', ' + formatDate(receipt.receiptDate)
    },
    nameOf(receipt) {
      return payerName(receipt)
    },
    statusOf(receipt) {
      return RECEIPT_STATUSES[receipt.status]
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(date) {
      return formatDate(date)
    }
  }
}
</script>

<style scoped>
.card-line {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.amount {
  white-space: nowrap;
}

.card-meta {
  font-size: 14px;
}

/* Cells of the table inside */
:deep(.nowrap) {
  white-space: nowrap;
}

:deep(.member-cell) {
  font-weight: 600;
}

:deep(.text-cell) {
  min-width: 120px;
  overflow-wrap: anywhere;
}

.note {
  display: block;
  font-size: 14px;
}
</style>
