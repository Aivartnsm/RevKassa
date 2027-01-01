<template>
  <!-- What the member's balance in one city is made of: open claims, the unpaid bar by month and the newest receipts -->
  <section class="card member-claims" :aria-labelledby="'claims-title-' + cityClaims.cityId">
    <h2 :id="'claims-title-' + cityClaims.cityId">Mille eest{{ cityName ? ' · ' + cityName : '' }}</h2>
    <p v-if="rows.length === 0" class="text-muted">Tasumata nõudeid pole.</p>
    <template v-else>
      <p class="text-muted hint">Makse katab enne need nõuded ja ostud, mis lisati varem.</p>
      <ul class="lines">
        <li v-for="row in shownRows" :key="row.key" class="line">
          <span class="line-text">
            <span class="line-title">{{ row.title }}</span>
            <span class="line-meta" :class="row.isLate ? 'text-debt' : 'text-muted'">{{ row.meta }}</span>
          </span>
          <span class="line-amount">{{ formatEuro(row.amountCents) }}</span>
        </li>
      </ul>
      <button v-if="rows.length > shownRows.length" type="button" class="btn btn-secondary" @click="isExpanded = true">
        Näita kõiki ({{ rows.length }})
      </button>
    </template>

    <details v-if="cityClaims.receipts.length > 0" class="receipts">
      <summary>Viimased laekumised ({{ cityClaims.receipts.length }})</summary>
      <ul class="lines">
        <li v-for="receipt in cityClaims.receipts" :key="receipt.receiptId" class="line">
          <span class="line-text">
            <span class="line-title">{{ formatDate(receipt.receiptDate) }}</span>
            <span v-if="receipt.description" class="line-meta text-muted">{{ receipt.description }}</span>
          </span>
          <span class="line-amount">{{ formatEuro(receipt.amountCents) }}</span>
        </li>
      </ul>
    </details>
  </section>
</template>

<script>
import { todayInTallinn } from '@/utils/dateRanges'
import { formatDate, formatEuro } from '@/utils/format'
import { openRows } from '@/utils/memberClaims'

// A longer list would push the payment details far down on a phone
const ROWS_SHOWN = 6

export default {
  name: 'MemberClaims',
  props: {
    // An item of GET /api/me/claims
    cityClaims: {
      type: Object,
      required: true
    },
    // Empty for a member with only one city
    cityName: {
      type: String,
      default: ''
    }
  },
  data() {
    return {
      isExpanded: false
    }
  },
  computed: {
    rows() {
      return openRows(this.cityClaims, todayInTallinn())
    },
    shownRows() {
      // One hidden row is shown instead of a button
      return this.isExpanded || this.rows.length <= ROWS_SHOWN + 1 ? this.rows : this.rows.slice(0, ROWS_SHOWN)
    }
  },
  methods: {
    formatDate(value) {
      return formatDate(value)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    }
  }
}
</script>

<style scoped>
.member-claims {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

h2 {
  font-size: 21px;
}

.hint,
.line-meta {
  font-size: 14px;
}

.lines {
  margin: 0;
  padding: 0;
  list-style: none;
}

.line {
  padding: 10px 0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  border-top: 1px solid var(--color-line);
}

.line-text {
  min-width: 0;
  display: flex;
  flex-direction: column;
  overflow-wrap: anywhere;
}

.line-title {
  font-weight: 600;
}

.line-amount {
  flex: 0 0 auto;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.receipts summary {
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  font-weight: 600;
  cursor: pointer;
}

.receipts summary::before {
  content: '▸';
  margin-right: 8px;
}

.receipts[open] summary::before {
  content: '▾';
}
</style>
