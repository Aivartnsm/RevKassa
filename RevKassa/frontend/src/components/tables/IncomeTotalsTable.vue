<template>
  <!-- The same four numbers on every row: by month or by source -->
  <section class="table-section">
    <h2>{{ title }}</h2>
    <p v-if="rows.length === 0" class="card text-muted">Tasutud nõudeid pole.</p>
    <div v-else class="table-card">
      <table class="data-table">
        <thead>
          <tr>
            <th>{{ rowHeading }}</th>
            <th class="num">Tasutud nõuded</th>
            <th class="num">Laekumised</th>
            <th class="num">Vahe</th>
            <th class="num">Nõudeid</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.key" :class="{ 'row--on': row.key === selectedKey }">
            <td class="row-label">{{ row.label }}</td>
            <td class="num">{{ formatEuro(row.totals.settledCents) }}</td>
            <td class="num">{{ formatEuro(row.totals.receivedCents) }}</td>
            <td class="num">{{ formatEuro(row.totals.differenceCents) }}</td>
            <td class="num">{{ row.totals.settledCount }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<script>
import { formatEuro } from '@/utils/format'

export default {
  name: 'IncomeTotalsTable',
  props: {
    title: {
      type: String,
      required: true
    },
    // The heading of the first column
    rowHeading: {
      type: String,
      required: true
    },
    // [{ key, label, totals: { settledCents, receivedCents, differenceCents, settledCount } }]
    rows: {
      type: Array,
      required: true
    },
    // The row chosen above the table
    selectedKey: {
      type: String,
      default: ''
    }
  },
  methods: {
    formatEuro(cents) {
      return formatEuro(cents)
    }
  }
}
</script>

<style scoped>
.table-section {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.row-label {
  font-weight: 600;
  white-space: nowrap;
}

.row--on {
  background: var(--color-surface-raised);
}

@media (max-width: 767px) {
  .data-table th,
  .data-table td {
    padding-left: 6px;
    padding-right: 6px;
    font-size: 15px;
  }

  .data-table th.num,
  .row-label {
    white-space: normal;
  }
}
</style>
