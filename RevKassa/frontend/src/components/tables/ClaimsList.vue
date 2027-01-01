<template>
  <RecordsTable :rows="claims" id-field="claimId" :columns="columns" :sort="sort" :descending="descending" :can-edit="canEdit" :editing-id="editingId"
                :cell-class="cellClass" :describe="describe" @event-sort="$emit('event-sort', $event)" @event-edit="$emit('event-edit', $event)"
                @event-delete="$emit('event-delete', $event)">
    <template #cell="{ column, row }">
      <StatusPill v-if="column === 'status'" :label="statusOf(row).label" :tone="statusOf(row).tone" />
      <template v-else>{{ cellText(column, row) }}</template>
      <span v-if="column === 'description' && row.note" class="text-muted note">{{ row.note }}</span>
    </template>
    <template #card="{ row }">
      <div class="card-line">
        <strong>{{ nameOf(row) }}</strong>
        <strong class="amount">{{ formatEuro(row.amountCents) }}</strong>
      </div>
      <div>{{ row.description }}<span v-if="row.note" class="text-muted note">{{ row.note }}</span></div>
      <div class="card-line">
        <StatusPill :label="statusOf(row).label" :tone="statusOf(row).tone" />
        <span v-if="row.remainingCents > 0" :class="{ 'text-debt': isLate(row) }">Jääk {{ formatEuro(row.remainingCents) }}</span>
      </div>
      <div class="text-muted card-meta">
        {{ formatDate(row.claimDate) }} ·
        <template v-if="row.settledOn">tasutud {{ formatDate(row.settledOn) }}</template>
        <template v-else>tähtaeg {{ formatDate(row.dueDate) }}</template>
        <template v-if="row.source"> · {{ row.source }}</template>
        <template v-if="row.transactionType"> · {{ row.transactionType }}</template>
      </div>
    </template>
    <template #edit="{ row }"><slot name="edit" :claim="row" /></template>
  </RecordsTable>
</template>

<script>
import StatusPill from '@/components/common/StatusPill.vue'
import RecordsTable from '@/components/tables/RecordsTable.vue'
import { CLAIM_STATUSES, claimColumns, isOverdue } from '@/utils/claims'
import { todayInTallinn } from '@/utils/dateRanges'
import { formatDate, formatEuro } from '@/utils/format'

const DATE_COLUMNS = ['claimDate', 'dueDate', 'settledOn', 'month', 'settledMonth']

export default {
  name: 'ClaimsList',
  components: { RecordsTable, StatusPill },
  props: {
    claims: {
      type: Array,
      required: true
    },
    // ALL, OPEN or SETTLED
    view: {
      type: String,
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
    // The claim whose form (slot "edit") is open under its row
    editingId: {
      type: Number,
      default: null
    }
  },
  emits: ['event-sort', 'event-edit', 'event-delete'],
  data() {
    return {
      today: todayInTallinn()
    }
  },
  computed: {
    columns() {
      return claimColumns(this.view)
    }
  },
  methods: {
    cellText(name, claim) {
      switch (name) {
        case 'member':
          return this.nameOf(claim)
        case 'amount':
          return formatEuro(claim.amountCents)
        case 'running':
          return formatEuro(claim.runningCents)
        case 'remaining':
          return formatEuro(claim.remainingCents)
        // "mm-yyyy" and "yyyy-mm", as in the sheet
        case 'month':
          return claim.claimDate.slice(5, 7) + '-' + claim.claimDate.slice(0, 4)
        case 'settledMonth':
          return claim.settledOn ? claim.settledOn.slice(0, 7) : ''
        case 'claimDate':
        case 'dueDate':
        case 'settledOn':
          return claim[name] ? formatDate(claim[name]) : ''
        default:
          return claim[name]
      }
    },
    cellClass(name, claim) {
      return {
        nowrap: DATE_COLUMNS.includes(name),
        'member-cell': name === 'member',
        'text-cell': name === 'description',
        'text-debt': (name === 'remaining' || name === 'dueDate') && this.isLate(claim)
      }
    },
    describe(claim) {
      return this.nameOf(claim) + ', ' + claim.description
    },
    nameOf(claim) {
      return claim.registerName || claim.memberName
    },
    statusOf(claim) {
      return CLAIM_STATUSES[claim.status]
    },
    isLate(claim) {
      return isOverdue(claim, this.today)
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
.note {
  display: block;
  font-size: 14px;
}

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
</style>
