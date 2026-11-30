<template>
  <main class="admin-page">
    <h1>Müügiaruanne</h1>
    <p class="text-muted">Müüdud kogused, tulu ja marginaal toodete kaupa. Tühistatud oste ei arvestata.</p>

    <div class="range card">
      <div class="presets" role="group" aria-label="Kiirvalik">
        <button v-for="preset in presets" :key="preset.id" type="button" class="preset"
                :class="{ 'preset--active': activePreset === preset.id }" :aria-pressed="activePreset === preset.id"
                @click="choosePreset(preset.id)">{{ preset.label }}</button>
      </div>
      <div class="dates">
        <label class="field">
          Alates
          <input v-model="range.from" type="date" class="input-compact" :aria-invalid="isRangeInvalid">
        </label>
        <label class="field">
          Kuni
          <input v-model="range.to" type="date" class="input-compact" :aria-invalid="isRangeInvalid">
        </label>
      </div>
    </div>

    <p v-if="errorMessage" class="alert-danger" role="alert">{{ errorMessage }}</p>
    <p v-if="isLoading && !report" class="text-muted" role="status">Laen aruannet…</p>

    <template v-if="report">
      <div class="table-card" :class="{ 'is-loading': isLoading }">
        <table class="data-table">
          <thead>
            <tr>
              <th>Toode</th>
              <th>Kuude kaupa (tk)</th>
              <th class="num">Kokku (tk)</th>
              <th class="num">Tulu</th>
              <th class="num">Ostuhind</th>
              <th class="num">Marginaal</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="product in report.products" :key="product.productId" :class="{ 'row-unsold': product.quantity === 0 }">
              <td class="product-name">
                {{ product.name }}<span v-if="!product.active" class="text-muted"> (peidetud)</span>
              </td>
              <td class="text-muted months">{{ monthsText(product) }}</td>
              <td class="num quantity">{{ product.quantity }}</td>
              <td class="num">{{ formatEuro(product.revenueCents) }}</td>
              <td class="num">
                <template v-if="product.costCents !== null">{{ formatEuro(product.costCents) }}</template>
                <template v-else-if="product.quantity > 0">
                  —
                  <router-link :to="{ name: 'admin-product', params: { id: product.productId } }" class="cost-missing">
                    Ostuhind määramata
                  </router-link>
                </template>
                <template v-else>—</template>
              </td>
              <td class="num">{{ marginText(product.marginCents, product.revenueCents) }}</td>
            </tr>
          </tbody>
          <tfoot>
            <tr>
              <td>Kokku</td>
              <td class="text-muted">{{ rangeText }}</td>
              <td class="num">{{ report.totalQuantity }}</td>
              <td class="num">{{ formatEuro(report.totalRevenueCents) }}</td>
              <td class="num">{{ formatEuro(report.totalCostCents) }}</td>
              <td class="num">{{ marginText(report.totalMarginCents, revenueWithCost) }}</td>
            </tr>
          </tfoot>
        </table>
      </div>
      <p v-if="report.unitsWithoutCost > 0" class="text-muted cost-note">
        {{ report.unitsWithoutCost }} tk ilma ostuhinnata, marginaalist välja jäetud. Lisa ostuhind toote juures või tarnel.
      </p>
    </template>
  </main>
</template>

<script>
import AdminReportService from '@/api-services/AdminReportService'
import { matchingPreset, presetRange, RANGE_PRESETS } from '@/utils/dateRanges'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro, formatMonth } from '@/utils/format'

const DATE_RANGE_INVALID = 142
const DEFAULT_PRESET = 'thisMonth'

export default {
  name: 'AdminReportsView',
  data() {
    return {
      presets: RANGE_PRESETS,
      range: presetRange(DEFAULT_PRESET),
      report: null,
      isLoading: false,
      errorMessage: '',
      // Only the newest request may fill the table when dates change quickly
      requestNumber: 0
    }
  },
  computed: {
    activePreset() {
      return matchingPreset(this.range)
    },
    isRangeInvalid() {
      return this.range.from !== '' && this.range.to !== '' && this.range.from > this.range.to
    },
    // For "Kõik" the server fills in the real range (first sale until today)
    rangeText() {
      if (!this.report.from && !this.report.to) {
        return 'kogu aeg'
      }
      return (this.report.from ? formatDate(this.report.from) : '…') + ' – ' + (this.report.to ? formatDate(this.report.to) : '…')
    },
    // The margin % of the total is counted only over products whose every unit has a purchase price
    revenueWithCost() {
      return this.report.products
        .filter(product => product.marginCents !== null)
        .reduce((sum, product) => sum + product.revenueCents, 0)
    }
  },
  watch: {
    range: {
      deep: true,
      handler() {
        this.loadReport()
      }
    }
  },
  methods: {
    loadReport() {
      if (this.isRangeInvalid) {
        this.errorMessage = 'Alguskuupäev on pärast lõppkuupäeva.'
        return
      }
      const requestNumber = ++this.requestNumber
      this.isLoading = true
      this.errorMessage = ''
      AdminReportService.getSalesReport(this.range.from, this.range.to)
        .then(response => {
          if (requestNumber === this.requestNumber) {
            this.report = response.data
          }
        })
        .catch(error => {
          if (requestNumber === this.requestNumber) {
            this.errorMessage = this.messageFor(error)
          }
        })
        .finally(() => {
          if (requestNumber === this.requestNumber) {
            this.isLoading = false
          }
        })
    },
    // Fills the dates; the admin can change them afterwards
    choosePreset(presetId) {
      this.range = presetRange(presetId)
    },
    // "okt 34 · nov 28"
    monthsText(product) {
      return product.months.map(month => formatMonth(month.month) + ' ' + month.quantity).join(' · ')
    },
    // "12,40 € (31 %)"; "—" when a purchase price is missing
    marginText(marginCents, revenueCents) {
      if (marginCents === null) {
        return '—'
      }
      if (revenueCents === 0) {
        return formatEuro(marginCents)
      }
      return formatEuro(marginCents) + ' (' + Math.round(marginCents * 100 / revenueCents) + ' %)'
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    messageFor(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      if (errorCode === DATE_RANGE_INVALID) {
        return 'Alguskuupäev on pärast lõppkuupäeva.'
      }
      return error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
    }
  },
  beforeMount() {
    this.loadReport()
  }
}
</script>

<style scoped>
.range {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-end;
  gap: 14px;
}

.presets {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.preset {
  min-height: var(--touch-min);
  padding: 0 14px;
  border-radius: 999px;
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text);
  font-weight: 600;
}

.preset--active {
  border-color: var(--color-primary);
  background: var(--color-primary);
}

.dates {
  display: flex;
  gap: 10px;
}

.dates .input-compact {
  width: 160px;
  color-scheme: dark;
}

.data-table {
  min-width: 860px;
}

.is-loading {
  opacity: 0.6;
}

.product-name {
  font-weight: 600;
}

.quantity {
  font-weight: 700;
}

.months {
  font-size: 14px;
}

.row-unsold td {
  color: var(--color-text-muted);
}

.row-unsold .product-name {
  font-weight: 400;
}

.cost-missing {
  display: block;
  font-size: 13px;
}

tfoot td {
  border-top: 2px solid var(--color-line-strong);
  font-weight: 700;
}

.cost-note {
  font-size: 14px;
}

@media (max-width: 767px) {
  .dates {
    flex: 1 1 100%;
  }

  .dates .field {
    flex: 1 1 0;
  }

  .dates .input-compact {
    width: 100%;
  }
}
</style>
