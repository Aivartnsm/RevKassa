<template>
  <!-- One member's balance, open claims, unpaid bar by month and the treasurer's notes -->
  <div class="debt-detail">
    <div class="detail-header">
      <h2>{{ name }}</h2>
      <strong class="owed" :class="owedClass">{{ owedText }}</strong>
    </div>
    <p v-if="member.overdueCents > 0" class="text-debt">Üle tähtaja {{ formatEuro(member.overdueCents) }}</p>

    <p v-if="rows.length === 0" class="text-muted">{{ nothingOpenText }}</p>
    <template v-else>
      <p class="text-muted">Lahtisi nõudeid {{ detail.claims.length }}</p>
      <ol class="open-rows">
        <li v-for="row in rows" :key="row.key" class="open-row">
          <div class="row-line">
            <strong>{{ row.title }}</strong>
            <strong class="amount" :class="{ 'text-debt': row.isLate }">{{ formatEuro(row.remainingCents) }}</strong>
          </div>
          <div class="row-line text-muted row-meta">
            <span>{{ row.meta }}</span>
            <StatusPill :label="row.status.label" :tone="row.status.tone" />
          </div>
        </li>
      </ol>
    </template>

    <div v-if="canAddReceipt || canViewClaims" class="detail-links">
      <router-link v-if="canAddReceipt" class="btn btn-secondary" :to="{ name: 'admin-receipts', query: { add: member.memberId } }">Lisa laekumine</router-link>
      <router-link v-if="canViewClaims" class="btn btn-secondary" :to="{ name: 'admin-claims', query: { member: member.memberId } }">Kõik nõuded</router-link>
    </div>

    <DebtCommentForm v-if="isEditing" :key="member.memberId + '-' + member.version" :debt="member" :is-saving="isSaving" :error-message="saveError"
                     @event-save="$emit('event-save', $event)" @event-cancel="$emit('event-cancel')" />
    <div v-else class="notes">
      <dl>
        <dt class="text-muted">Kokkulepe</dt>
        <dd>{{ member.agreement || '–' }}</dd>
        <dt class="text-muted">Laekuri kommentaar</dt>
        <dd>{{ member.comment || '–' }}</dd>
      </dl>
      <button v-if="canEdit" type="button" class="btn btn-secondary" @click="$emit('event-edit')">Muuda kommentaari</button>
    </div>
  </div>
</template>

<script>
import StatusPill from '@/components/common/StatusPill.vue'
import DebtCommentForm from '@/components/forms/DebtCommentForm.vue'
import { canEdit, canView } from '@/utils/adminRights'
import { CLAIM_STATUSES, isOverdue } from '@/utils/claims'
import { todayInTallinn } from '@/utils/dateRanges'
import { barMonthText, debtName, nothingOpenText, owedClass, owedText } from '@/utils/debts'
import { formatDate, formatEuro } from '@/utils/format'

export default {
  name: 'DebtDetail',
  components: { DebtCommentForm, StatusPill },
  props: {
    // { member, claims, barMonths }
    detail: {
      type: Object,
      required: true
    },
    isEditing: {
      type: Boolean,
      default: false
    },
    isSaving: {
      type: Boolean,
      default: false
    },
    saveError: {
      type: String,
      default: ''
    }
  },
  emits: ['event-edit', 'event-save', 'event-cancel'],
  data() {
    return {
      canEdit: canEdit('DEBTS'),
      canAddReceipt: canEdit('RECEIPTS'),
      canViewClaims: canView('CLAIMS'),
      today: todayInTallinn()
    }
  },
  computed: {
    member() {
      return this.detail.member
    },
    name() {
      return debtName(this.member)
    },
    owedClass() {
      return owedClass(this.member.owedCents)
    },
    owedText() {
      return owedText(this.member.owedCents)
    },
    nothingOpenText() {
      return nothingOpenText(this.member.owedCents)
    },
    rows() {
      return [...this.detail.claims.map(this.claimRow), ...this.detail.barMonths.map(this.barRow)]
    }
  },
  methods: {
    claimRow(claim) {
      return {
        key: 'claim-' + claim.claimId,
        title: claim.description,
        meta: formatDate(claim.claimDate) + ' · tähtaeg ' + formatDate(claim.dueDate) + this.partText(claim),
        remainingCents: claim.remainingCents,
        status: CLAIM_STATUSES[claim.status],
        isLate: isOverdue(claim, this.today)
      }
    },
    // The bar has no due date
    barRow(barMonth) {
      return {
        key: 'bar-' + barMonth.cityId + '-' + barMonth.month,
        title: barMonthText(barMonth.month),
        meta: 'Ostud baarist' + this.partText(barMonth),
        remainingCents: barMonth.remainingCents,
        status: CLAIM_STATUSES[barMonth.status],
        isLate: false
      }
    },
    // The whole amount, when part of it is already paid
    partText(row) {
      return row.remainingCents === row.amountCents ? '' : ' · summa ' + formatEuro(row.amountCents)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    }
  }
}
</script>

<style scoped>
.debt-detail {
  display: flex;
  flex-direction: column;
  gap: 12px;
  overflow-wrap: anywhere;
}

.detail-header,
.row-line {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 4px 12px;
}

.detail-header {
  flex-wrap: wrap;
}

.owed {
  font-size: 18px;
}

.amount {
  white-space: nowrap;
}

.open-rows {
  margin: 0;
  padding: 0;
  border-top: 1px solid var(--color-line);
  list-style: none;
}

.open-row {
  padding: 10px 0;
  border-bottom: 1px solid var(--color-line);
}

.row-meta {
  margin-top: 4px;
  align-items: center;
  font-size: 14px;
}

.detail-links {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.notes {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 12px;
}

.notes dl {
  margin: 0;
}

.notes dt {
  font-size: 14px;
}

.notes dd {
  margin: 0 0 8px;
  white-space: pre-line;
}
</style>
