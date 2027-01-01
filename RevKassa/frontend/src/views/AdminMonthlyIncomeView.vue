<template>
  <main class="admin-page">
    <h1>Igakuised tulud{{ cityLabel }}</h1>

    <form class="filters card" aria-label="Aruande valikud" @submit.prevent>
      <label class="field">
        Kuu
        <select class="input-compact" :value="shownMonth" :disabled="!income" @change="choose({ month: $event.target.value })">
          <option v-for="month in months" :key="month" :value="month">{{ monthText(month) }}</option>
        </select>
      </label>
      <label class="field">
        Allikas
        <select class="input-compact" :value="filters.source" @change="choose({ source: $event.target.value })">
          <option value="">Kõik</option>
          <option v-for="(label, source) in sourceLabels" :key="source" :value="source">{{ label }}</option>
        </select>
      </label>
      <label class="bar-field">
        <input type="checkbox" :checked="filters.withoutBar" @change="choose({ withoutBar: $event.target.checked })">
        <span>Ilma baarita <span class="text-muted">– numbrid nagu laekuri tabelis</span></span>
      </label>
    </form>

    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>
    <p v-if="isLoading && !income" class="text-muted" role="status">Laen aruannet…</p>

    <div v-if="income" class="report" :class="{ 'is-loading': isLoading }" :aria-busy="isLoading">
      <FigureTiles :figures="figures" />
      <p class="bar-cash">
        Baar sularahas: <strong>{{ formatEuro(income.barCashCents) }}</strong>
        <span class="text-muted"> – kohapeal makstud ostud, ei kuulu ühegi teise arvu sisse ega sõltu allikast</span>
      </p>

      <div class="columns">
        <section class="table-section">
          <h2>Nõude nime järgi</h2>
          <p v-if="income.claimNames.length === 0" class="card text-muted">Selle valikuga tasutud nõudeid pole.</p>
          <div v-else class="table-card">
            <table class="data-table">
              <thead>
                <tr><th>Nõue</th><th class="num">Arv</th><th class="num">Summa</th><th class="num">Osakaal</th></tr>
              </thead>
              <tbody>
                <tr v-for="name in income.claimNames" :key="name.description">
                  <td class="text-cell">{{ name.description }}</td>
                  <td class="num">{{ name.settledCount }}</td>
                  <td class="num">{{ formatEuro(name.settledCents) }}</td>
                  <td class="num">{{ shareText(name.share) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>
        <ClaimNamesChart :claim-names="income.claimNames" />
      </div>

      <IncomeTotalsTable :title="'Allikate võrdlus · ' + monthText(income.month)" row-heading="Allikas" :rows="sourceRows" :selected-key="filters.source" />
      <IncomeTotalsTable title="Viimased 20 kuud" row-heading="Kuu" :rows="monthRows" :selected-key="income.month" />

      <section v-if="income.claims.length > 0" class="table-section">
        <h2>Tasutud nõuded · {{ monthText(income.month) }}</h2>
        <div class="table-card">
          <table class="data-table">
            <thead>
              <tr>
                <th>Nõue</th><th>Tunnus</th><th>Liige</th><th>Nõude kuupäev</th><th>Tasutud</th><th class="num">Summa</th><th>Allikas</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(claim, index) in income.claims" :key="claimKey(claim, index)">
                <td class="text-cell">{{ claim.description }}</td>
                <td class="nowrap">{{ claimMonthText(claim.claimMonth) }}</td>
                <td class="member-cell">{{ claim.registerName || claim.memberName }}</td>
                <td class="nowrap">{{ claim.claimDate ? formatDate(claim.claimDate) : '–' }}</td>
                <td class="nowrap">{{ formatDate(claim.settledOn) }}</td>
                <td class="num">{{ formatEuro(claim.amountCents) }}</td>
                <td class="nowrap">{{ claim.source || sourceLabels[claim.sourceGroup] }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminMonthlyIncomeService from '@/api-services/AdminMonthlyIncomeService'
import ClaimNamesChart from '@/components/common/ClaimNamesChart.vue'
import FigureTiles from '@/components/common/FigureTiles.vue'
import IncomeTotalsTable from '@/components/tables/IncomeTotalsTable.vue'
import { adminCityLabel } from '@/utils/adminCity'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro, formatMonth } from '@/utils/format'
import { claimMonthText, filtersFromQuery, incomeParams, monthOptions, queryFromFilters, shareText } from '@/utils/monthlyIncome'
import { REPORT_GROUPS } from '@/utils/receipts'

export default {
  name: 'AdminMonthlyIncomeView',
  components: { ClaimNamesChart, FigureTiles, IncomeTotalsTable },
  data() {
    return {
      sourceLabels: REPORT_GROUPS,
      // Kept in the address, so the same report can be opened again
      filters: filtersFromQuery(this.$route.query),
      cities: [],
      income: null,
      isLoading: false,
      loadError: '',
      // Only the answer to the latest request is shown
      requestNumber: 0
    }
  },
  computed: {
    cityLabel() {
      return adminCityLabel(this.cities)
    },
    // Until one is chosen, the newest month the server answered with
    shownMonth() {
      return this.filters.month || (this.income ? this.income.month : '')
    },
    months() {
      return this.income ? monthOptions(this.income.months, this.shownMonth) : []
    },
    figures() {
      const totals = this.income.totals
      return [
        { label: 'Tasutud nõuded kokku', value: formatEuro(totals.settledCents) },
        { label: 'Laekumised kokku', value: formatEuro(totals.receivedCents) },
        { label: 'Tasutud nõuete arv', value: totals.settledCount },
        { label: 'Vahe (laekumised − nõuded)', value: formatEuro(totals.differenceCents) }
      ]
    },
    sourceRows() {
      return this.income.sources.map(row => ({ key: row.source, label: REPORT_GROUPS[row.source], totals: row.totals }))
    },
    monthRows() {
      return this.income.recentMonths.map(row => ({ key: row.month, label: this.monthText(row.month), totals: row.totals }))
    }
  },
  methods: {
    // The month shown stays when another choice changes, also when it was not chosen but the newest one
    choose(change) {
      this.filters = { ...this.filters, month: this.shownMonth, ...change }
      this.$router.replace({ query: queryFromFilters(this.filters) })
      this.load()
    },
    load() {
      const requestNumber = ++this.requestNumber
      this.isLoading = true
      AdminMonthlyIncomeService.getMonthlyIncome(incomeParams(this.filters))
        .then(response => {
          if (requestNumber === this.requestNumber) {
            this.income = response.data
            this.loadError = ''
          }
        })
        .catch(error => {
          if (requestNumber === this.requestNumber) {
            // The old numbers would not match the choices above them
            this.income = null
            this.loadError = getErrorMessageFor(error)
          }
        })
        .finally(() => {
          if (requestNumber === this.requestNumber) {
            this.isLoading = false
          }
        })
    },
    // The page works without the names: only the city after the heading is missing then
    loadCities() {
      AdminCityService.getCities()
        .then(response => this.cities = response.data)
        .catch(() => this.cities = [])
    },
    // The bar's rows have no id of their own
    claimKey(claim, index) {
      return claim.claimId === null ? 'bar-' + index : claim.claimId
    },
    monthText(month) {
      return formatMonth(month, 'long')
    },
    claimMonthText(month) {
      return claimMonthText(month)
    },
    shareText(share) {
      return shareText(share)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(date) {
      return formatDate(date)
    }
  },
  beforeMount() {
    this.loadCities()
    this.load()
  }
}
</script>

<style scoped>
h1 {
  font-size: 34px;
}

.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px 16px;
}

.filters .field {
  flex: 0 1 220px;
}

.filters .input-compact {
  width: 100%;
}

.bar-field {
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 10px;
}

.bar-field input {
  width: 22px;
  height: 22px;
  flex: 0 0 auto;
  accent-color: var(--color-primary);
}

.report {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.is-loading {
  opacity: 0.6;
}

.columns {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-items: start;
  gap: 16px;
}

.table-section {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.text-cell {
  min-width: 120px;
  overflow-wrap: anywhere;
}

.member-cell {
  font-weight: 600;
}

.nowrap {
  white-space: nowrap;
}

@media (max-width: 1199px) {
  .columns {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 767px) {
  h1 {
    font-size: 28px;
  }

  .filters .field {
    flex: 1 1 170px;
  }

  .data-table th,
  .data-table td {
    padding-left: 10px;
    padding-right: 10px;
  }
}
</style>
