<template>
  <main class="valve-page">
    <div class="valve-header">
      <h1>Valve{{ cityName ? ' · ' + cityName : '' }}</h1>
      <button type="button" class="btn btn-secondary" @click="finishWatch">Lõpeta valve</button>
    </div>
    <div class="chip-row" role="group" aria-label="Valve vaade">
      <button type="button" class="chip" :class="{ 'chip--active': !isLogOpen }" :aria-pressed="!isLogOpen" @click="isLogOpen = false">Loendus</button>
      <button type="button" class="chip" :class="{ 'chip--active': isLogOpen }" :aria-pressed="isLogOpen" @click="isLogOpen = true">Varasemad valved</button>
    </div>

    <!-- Loaded again each time it is opened, so the report just saved is there -->
    <ValveLog v-if="isLogOpen" />

    <!-- Hidden, not removed: what is already typed stays while looking at the log -->
    <div v-show="!isLogOpen" class="count-view">
      <p class="text-muted">
        Loe üle õlled ja kassa ning jäta järgmisele valvele märkused. Loendused salvestuvad kohe nagu inventuur.
        Tühjaks jäetud rida jäetakse vahele.
      </p>

      <p v-if="isLoading && !valve" class="text-muted" role="status">Laen…</p>
      <div v-else-if="loadError" class="alert-danger load-error" role="alert">
        <span>{{ loadError }}</span>
        <button type="button" class="btn btn-secondary" @click="load">Proovi uuesti</button>
      </div>

      <template v-else-if="valve">
        <section class="card notes-card" aria-labelledby="last-title">
          <h2 id="last-title">Viimase valve märkused</h2>
          <p v-if="valve.recentReports.length === 0" class="text-muted">Valve kandeid veel pole.</p>
          <article v-for="report in shownReports" :key="report.reportId" class="report">
            <div class="report-meta text-muted">{{ report.memberName }} · {{ formatDate(report.createdAt) }}</div>
            <p v-if="report.note" class="report-note">{{ report.note }}</p>
            <p v-if="reportCountsText(report)" class="text-muted report-counts">{{ reportCountsText(report) }}</p>
          </article>
        </section>

        <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>

        <form class="valve-form" novalidate @submit.prevent="save">
          <section class="count-section" aria-labelledby="beer-title">
            <h2 id="beer-title">Õlled</h2>
            <div class="table-card">
              <table class="data-table">
                <thead>
                  <tr>
                    <th>Toode</th>
                    <th class="num">Süsteemis</th>
                    <th>Loetud</th>
                    <th class="num">Vahe</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="product in valve.products" :key="product.productId">
                    <td class="product-name">{{ product.name }}</td>
                    <td class="num">{{ product.stockQty }}</td>
                    <td>
                      <input v-model="counted[product.productId]" class="input-compact count-input" inputmode="numeric"
                             placeholder="—" :aria-label="'Loetud: ' + product.name"
                             :aria-invalid="invalidIds.includes(product.productId)">
                    </td>
                    <td class="num difference" :class="differenceClass(product)">{{ differenceText(product) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>

          <section class="card cash-card" aria-labelledby="cash-title">
            <h2 id="cash-title">Kassa</h2>
            <p class="text-muted">Kassas peaks olema <strong class="cash-expected">{{ formatEuro(valve.cashBalanceCents) }}</strong></p>
            <label class="field">
              Kastis loetud (€)
              <input v-model="cashText" class="input-compact cash-input" inputmode="decimal" placeholder="jäta tühjaks, kui ei lugenud"
                     :aria-invalid="invalidField === 'cash'">
            </label>
            <p v-if="cashDifferenceText" class="text-muted">{{ cashDifferenceText }}</p>
          </section>

          <label class="field">
            Märkused viimasest valvest
            <textarea v-model="note" class="input note-input" rows="4" maxlength="1000"
                      placeholder="nt külmik pestud, Saku otsakorral, kraan tilgub"></textarea>
          </label>

          <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
          <div class="form-footer">
            <span class="text-muted">{{ countedText }}</span>
            <button type="submit" class="btn btn-primary" :disabled="isSaving">Salvesta</button>
          </div>
        </form>
      </template>
    </div>
  </main>
</template>

<script>
import ValveService from '@/api-services/ValveService'
import ValveLog from '@/components/tables/ValveLog.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro, parseEuroInput, parseWholeNumberInput, plural } from '@/utils/format'
import { baseCityId, memberBalances } from '@/utils/memberCity'
import { getSession } from '@/utils/session'
import { differenceClass, reportCountsText, signedCount } from '@/utils/valve'

const MAX_COUNT = 100000
const MAX_CENTS = 100000000
const SHOWN_REPORTS = 3
const NOT_ALLOWED = 161

export default {
  name: 'ValveView',
  components: { ValveLog },
  data() {
    return {
      valve: null,
      cityName: '',
      // Past reports instead of the count
      isLogOpen: false,
      isLoading: false,
      loadError: '',
      // productId → counted quantity as typed ('' = not counted)
      counted: {},
      cashText: '',
      note: '',
      invalidIds: [],
      invalidField: '',
      isSaving: false,
      errorMessage: '',
      successMessage: ''
    }
  },
  computed: {
    shownReports() {
      return this.valve.recentReports.slice(0, SHOWN_REPORTS)
    },
    countedProducts() {
      return this.valve.products.filter(product => this.countOf(product) !== null)
    },
    countedText() {
      return this.countedProducts.length + ' / ' + this.valve.products.length + ' toodet loetud'
    },
    cashCents() {
      return this.cashText.trim() === '' ? null : parseEuroInput(this.cashText)
    },
    // "Kastis on 2,50 € vähem, kui peaks" before saving
    cashDifferenceText() {
      if (this.cashCents === null) {
        return ''
      }
      const difference = this.cashCents - this.valve.cashBalanceCents
      if (difference === 0) {
        return 'Klapib: kastis on täpselt nii palju, kui peab.'
      }
      return 'Kastis on ' + formatEuro(Math.abs(difference)) + (difference < 0 ? ' vähem' : ' rohkem') + ', kui peaks.'
    }
  },
  methods: {
    // Always the tablet's or the home city, whatever city is picked for buying: named when there could be a doubt
    showCity() {
      const session = getSession()
      const balances = memberBalances(session)
      const city = balances.find(balance => balance.cityId === baseCityId(session))
      this.cityName = balances.length > 1 && city ? city.cityName : ''
    },
    // A PIN session lasts 30 min while the page is open; the server must know it before the 1-minute one runs out
    startWatch() {
      ValveService.startWatch()
        .then(() => this.load())
        .catch(error => this.handleLoadError(error))
    },
    load() {
      this.isLoading = true
      ValveService.getValve()
        .then(response => this.showValve(response.data))
        .catch(error => this.handleLoadError(error))
        .finally(() => this.isLoading = false)
    },
    // The admin may have just taken the level off the list
    handleLoadError(error) {
      if (error.response && (error.response.data || {}).errorCode === NOT_ALLOWED) {
        this.$router.replace({ name: 'buy' })
        return
      }
      this.loadError = getErrorMessageFor(error)
    },
    showValve(valve) {
      this.valve = valve
      this.counted = Object.fromEntries(valve.products.map(product => [product.productId, '']))
      this.loadError = ''
    },
    save() {
      this.successMessage = ''
      this.errorMessage = this.findProblem()
      if (this.errorMessage !== '') {
        return
      }
      this.isSaving = true
      const stockLines = this.countedProducts.map(product => ({ productId: product.productId, countedQty: this.countOf(product) }))
      ValveService.createReport({ note: this.note.trim() || null, stockLines: stockLines, cashCountedCents: this.cashCents })
        .then(response => this.handleSaved(response.data, stockLines.length))
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isSaving = false)
    },
    handleSaved(valve, countedCount) {
      const cashCounted = this.cashCents !== null
      this.showValve(valve)
      this.cashText = ''
      this.note = ''
      const parts = ['Valve kanne salvestatud.']
      if (countedCount > 0) {
        parts.push(plural(countedCount, 'toode', 'toodet') + ' loetud.')
      }
      if (cashCounted) {
        parts.push('Kassa loendus märgitud.')
      }
      this.successMessage = parts.join(' ')
    },
    findProblem() {
      this.invalidIds = this.valve.products
        .filter(product => this.counted[product.productId].trim() !== '' && this.countOf(product) === null)
        .map(product => product.productId)
      if (this.invalidIds.length > 0) {
        this.invalidField = ''
        return 'Kontrolli märgitud ridu: loetud kogus on täisarv 0 või rohkem.'
      }
      if (this.cashText.trim() !== '' && (this.cashCents === null || this.cashCents > MAX_CENTS)) {
        this.invalidField = 'cash'
        return 'Sisesta kassa summa eurodes, nt 152,50, või jäta väli tühjaks.'
      }
      this.invalidField = ''
      if (this.countedProducts.length === 0 && this.cashCents === null && this.note.trim() === '') {
        return 'Loe midagi üle või kirjuta märkus.'
      }
      return ''
    },
    // null while the field is empty or not a valid count
    countOf(product) {
      const count = parseWholeNumberInput(this.counted[product.productId])
      return count === null || count > MAX_COUNT ? null : count
    },
    // null while the product is not counted
    differenceOf(product) {
      const count = this.countOf(product)
      return count === null ? null : count - product.stockQty
    },
    differenceText(product) {
      const difference = this.differenceOf(product)
      return difference === null ? '' : signedCount(difference)
    },
    differenceClass(product) {
      return differenceClass(this.differenceOf(product))
    },
    reportCountsText(report) {
      return reportCountsText(report)
    },
    finishWatch() {
      this.$router.push({ name: 'buy' })
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    }
  },
  beforeMount() {
    this.showCity()
    this.startWatch()
  },
  // Back to the 1-minute PIN session. Not after logging out: there is no session left to change
  beforeUnmount() {
    if (getSession() !== null) {
      ValveService.endWatch().catch(() => {
        // The session ends on its own clock anyway
      })
    }
  }
}
</script>

<style scoped>
/* Phone first: one column */
.valve-page {
  padding: 16px;
}

.valve-page,
.count-view {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.valve-header {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}

.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip {
  min-height: 40px;
  padding: 0 14px;
  border-radius: 999px;
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text);
  font-weight: 600;
}

.chip--active {
  border-color: var(--color-primary);
  background: var(--color-primary);
}

.valve-page h2 {
  font-size: 19px;
}

.load-error {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.notes-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.report {
  padding-top: 10px;
  border-top: 1px solid var(--color-line);
}

.report:first-of-type {
  padding-top: 0;
  border-top: none;
}

.report-meta,
.report-counts {
  font-size: 14px;
}

.report-note {
  margin: 4px 0 0;
  white-space: pre-line;
}

.valve-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.count-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.product-name {
  font-weight: 600;
}

.count-input {
  width: 72px;
  min-height: 44px;
}

/* Phone: the four columns fit without scrolling sideways */
.data-table th,
.data-table td {
  padding-left: 10px;
  padding-right: 10px;
}

.difference {
  font-weight: 700;
}

.cash-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.cash-expected {
  color: var(--color-text);
}

.cash-input {
  width: 100%;
  max-width: 300px;
  min-height: 44px;
}

.note-input {
  height: auto;
  padding: 12px 14px;
  resize: vertical;
}

.form-footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
  gap: 14px;
}

@media (max-width: 767px) {
  .form-footer .btn {
    flex: 1 1 100%;
  }
}

/* Tablet: wider, the notes beside the counts would split the attention, so one column stays */
@media (min-width: 1024px) {
  .valve-page {
    max-width: 900px;
    margin: 0 auto;
    padding: 24px;
  }
}
</style>
