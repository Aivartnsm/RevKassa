<template>
  <!-- Who owes and how much. Where the page has no room beside the list, the chosen member's details (slot) open under the row -->
  <div class="table-card">
    <table class="data-table">
      <thead>
        <tr>
          <th class="num wide-only">Jrk</th>
          <th>Liige</th>
          <th class="num wide-only">Lahtisi nõudeid</th>
          <th class="num">Saldo</th>
          <th class="num">Üle tähtaja</th>
        </tr>
      </thead>
      <tbody>
        <template v-for="(debt, index) in debts" :key="debt.memberId">
          <tr class="debt-row" :class="{ 'debt-row--on': debt.memberId === selectedId }" @click="$emit('event-select', debt.memberId)">
            <td class="num text-muted wide-only">{{ index + 1 }}</td>
            <td>
              <!-- The click reaches the row -->
              <button type="button" class="name-button" :aria-pressed="debt.memberId === selectedId">{{ nameOf(debt) }}</button>
              <span class="text-muted meta">{{ metaOf(debt) }}</span>
              <span v-if="debt.comment" class="meta comment">{{ debt.comment }}</span>
            </td>
            <td class="num wide-only">{{ debt.openClaimCount }}</td>
            <td class="num owed" :class="owedClass(debt)">{{ formatEuro(debt.owedCents) }}</td>
            <td class="num" :class="{ 'text-debt': debt.overdueCents > 0 }">{{ debt.overdueCents > 0 ? formatEuro(debt.overdueCents) : '–' }}</td>
          </tr>
          <tr v-if="isDetailInside && debt.memberId === selectedId" class="detail-row">
            <td colspan="5"><slot name="detail" /></td>
          </tr>
        </template>
      </tbody>
    </table>
  </div>
</template>

<script>
import { debtName, owedClass, unitText } from '@/utils/debts'
import { formatEuro } from '@/utils/format'

export default {
  name: 'DebtsList',
  props: {
    debts: {
      type: Array,
      required: true
    },
    selectedId: {
      type: Number,
      default: null
    },
    isDetailInside: {
      type: Boolean,
      default: false
    }
  },
  // The id of the member clicked
  emits: ['event-select'],
  methods: {
    nameOf(debt) {
      return debtName(debt)
    },
    metaOf(debt) {
      return [debt.levelName, unitText(debt)].filter(Boolean).join(' · ')
    },
    owedClass(debt) {
      return owedClass(debt.owedCents)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    }
  }
}
</script>

<style scoped>
.data-table th.num {
  white-space: normal;
}

.debt-row {
  cursor: pointer;
}

.debt-row:hover,
.debt-row--on {
  background: var(--color-surface-raised);
}

.debt-row--on td:first-child {
  box-shadow: inset 3px 0 0 var(--color-accent);
}

.name-button {
  min-height: 32px;
  padding: 0;
  border: 0;
  background: transparent;
  font-weight: 600;
  text-align: left;
}

.owed {
  font-weight: 600;
}

.meta {
  display: block;
  font-size: 14px;
}

.comment {
  display: -webkit-box;
  overflow: hidden;
  overflow-wrap: anywhere;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.detail-row td {
  padding: 16px 14px;
  background: var(--color-bg);
}

@media (max-width: 767px) {
  .wide-only {
    display: none;
  }

  .data-table th,
  .data-table td {
    padding-left: 10px;
    padding-right: 10px;
  }

  .debt-row--on td:nth-child(2) {
    box-shadow: inset 3px 0 0 var(--color-accent);
  }

  .name-button {
    min-height: var(--touch-min);
  }
}
</style>
