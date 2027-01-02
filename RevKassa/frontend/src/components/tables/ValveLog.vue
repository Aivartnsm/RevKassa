<template>
  <!-- Past valve reports of the city, newest first; an opened one shows the beer and the cash as they were that day -->
  <div class="valve-log">
    <p v-if="errorMessage" class="alert-danger" role="alert">{{ errorMessage }}</p>
    <p v-if="isLoading && reports.length === 0" class="text-muted" role="status">Laen…</p>
    <p v-else-if="!errorMessage && reports.length === 0" class="card text-muted">Valve kandeid veel pole.</p>

    <ul v-if="reports.length > 0" class="reports">
      <li v-for="report in reports" :key="report.reportId" class="report">
        <button type="button" class="report-toggle" :aria-expanded="openId === report.reportId" @click="toggle(report)">
          <span class="report-title">{{ formatDate(report.createdAt) }} · {{ report.memberName }}</span>
          <span class="text-muted report-summary">{{ summaryOf(report) }}</span>
        </button>

        <div v-if="openId === report.reportId" class="report-detail">
          <p v-if="report.note" class="report-note">{{ report.note }}</p>
          <p v-if="detailError" class="alert-danger" role="alert">{{ detailError }}</p>
          <p v-else-if="!detail" class="text-muted" role="status">Laen…</p>
          <template v-else>
            <p v-if="detail.lines.length === 0" class="text-muted">{{ noLinesText(report) }}</p>
            <table v-else class="data-table">
              <thead>
                <tr>
                  <th>Toode</th>
                  <th class="num">Süsteemis</th>
                  <th class="num">Loetud</th>
                  <th class="num">Vahe</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="line in detail.lines" :key="line.productId">
                  <td class="product-name">{{ line.name }}</td>
                  <td class="num">{{ line.expectedQty }}</td>
                  <td class="num" :class="{ 'text-muted': line.countedQty === null }">{{ line.countedQty === null ? 'lugemata' : line.countedQty }}</td>
                  <td class="num difference" :class="differenceClass(line.difference)">{{ line.difference === null ? '—' : signedCount(line.difference) }}</td>
                </tr>
              </tbody>
              <tfoot>
                <tr>
                  <th>Loetud tooted kokku</th>
                  <td class="num">{{ totals.expectedQty }}</td>
                  <td class="num">{{ totals.countedQty }}</td>
                  <td class="num difference" :class="differenceClass(totals.difference)">{{ signedCount(totals.difference) }}</td>
                </tr>
              </tfoot>
            </table>
            <p v-if="report.cashCountedCents === null" class="text-muted">Kassat ei loetud.</p>
            <p v-else>
              <strong>Kassa:</strong> süsteemis {{ formatEuro(report.cashExpectedCents) }}, loetud {{ formatEuro(report.cashCountedCents) }},
              vahe <span class="difference" :class="differenceClass(report.cashDifferenceCents)">{{ signedEuro(report.cashDifferenceCents) }}</span>
            </p>
          </template>
        </div>
      </li>
    </ul>
    <button v-if="hasNext" type="button" class="btn btn-secondary older" :disabled="isLoading" @click="loadReports(page + 1)">Näita vanemaid</button>
  </div>
</template>

<script>
import AdminValveService from '@/api-services/AdminValveService'
import ValveService from '@/api-services/ValveService'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro } from '@/utils/format'
import { countTotals, differenceClass, reportCountsText, signedCount } from '@/utils/valve'

export default {
  name: 'ValveLog',
  props: {
    // The admin's page: the city picked in the admin menu, not the one the member watches in
    isAdmin: {
      type: Boolean,
      default: false
    }
  },
  data() {
    return {
      reports: [],
      page: 0,
      hasNext: false,
      isLoading: false,
      errorMessage: '',
      // One report is open at a time
      openId: null,
      detail: null,
      detailError: ''
    }
  },
  computed: {
    service() {
      return this.isAdmin ? AdminValveService : ValveService
    },
    totals() {
      return countTotals(this.detail.lines)
    }
  },
  methods: {
    loadReports(page) {
      this.isLoading = true
      this.service.getReports(page)
        .then(response => this.showReports(response.data))
        .catch(error => this.errorMessage = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    // A later page is added below the ones already shown; a report saved meanwhile moves the pages by one
    showReports(reportPage) {
      const shownIds = this.reports.map(report => report.reportId)
      this.reports = [...this.reports, ...reportPage.reports.filter(report => !shownIds.includes(report.reportId))]
      this.page = reportPage.page
      this.hasNext = reportPage.hasNext
      this.errorMessage = ''
    },
    toggle(report) {
      this.detail = null
      this.detailError = ''
      if (this.openId === report.reportId) {
        this.openId = null
        return
      }
      this.openId = report.reportId
      // An answer that comes after another report was opened is not shown
      this.service.getReport(report.reportId)
        .then(response => {
          if (this.openId === report.reportId) {
            this.detail = response.data
          }
        })
        .catch(error => {
          if (this.openId === report.reportId) {
            this.detailError = getErrorMessageFor(error)
          }
        })
    },
    summaryOf(report) {
      return reportCountsText(report) || 'ainult märkused'
    },
    noLinesText(report) {
      return report.productsCounted === null ? 'Õllesid ei loetud.' : 'See kanne on ajast, mil toodete kaupa loendusi veel ei salvestatud.'
    },
    differenceClass(difference) {
      return differenceClass(difference)
    },
    signedCount(difference) {
      return signedCount(difference)
    },
    signedEuro(cents) {
      return (cents > 0 ? '+' : '') + formatEuro(cents)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    }
  },
  beforeMount() {
    this.loadReports(0)
  }
}
</script>

<style scoped>
.valve-log {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.reports {
  margin: 0;
  padding: 0;
  list-style: none;
  border: 1px solid var(--color-line);
  border-radius: 14px;
  background: var(--color-surface);
  overflow: hidden;
}

.report + .report {
  border-top: 1px solid var(--color-line);
}

.report-toggle {
  width: 100%;
  min-height: var(--touch-min);
  padding: 12px 14px 12px 36px;
  position: relative;
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 2px 14px;
  border: none;
  background: none;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.report-toggle::before {
  content: '▸';
  position: absolute;
  left: 14px;
}

.report-toggle[aria-expanded="true"]::before {
  content: '▾';
}

.report-toggle:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: -2px;
}

.report-title,
.product-name {
  font-weight: 600;
}

.report-summary {
  font-size: 15px;
}

.report-detail {
  padding: 0 14px 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.report-note {
  white-space: pre-line;
  overflow-wrap: anywhere;
}

/* Phone: the four columns fit without scrolling sideways */
.data-table th,
.data-table td {
  padding: 8px;
}

.data-table tfoot th,
.data-table tfoot td {
  border-top: 1px solid var(--color-line);
  border-bottom: 0;
  color: var(--color-text);
  font-size: inherit;
  font-weight: 700;
  white-space: normal;
}

.difference {
  font-weight: 700;
}

.older {
  align-self: flex-start;
}
</style>
