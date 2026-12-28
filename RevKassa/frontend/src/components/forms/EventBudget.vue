<template>
  <!-- The event's planning sheet. Budget lines never touch balances or stock. -->
  <section class="card budget" aria-labelledby="budget-title">
    <h2 id="budget-title">Eelarve</h2>

    <div class="stats">
      <div v-for="stat in stats" :key="stat.label" class="stat">
        <span class="text-muted">{{ stat.label }}</span>
        <span class="stat-value" :class="stat.valueClass">{{ stat.value }}</span>
      </div>
    </div>
    <p v-if="budget.missingActualCount > 0" class="text-muted hint">
      {{ budget.missingActualCount }} real on tegelik summa veel sisestamata.
    </p>

    <p v-if="isEmpty" class="text-muted">Eelarve on tühi.{{ editable ? ' Lisa rida.' : '' }}</p>
    <div v-else class="table-card">
      <table class="data-table">
        <thead>
          <tr>
            <th>Kirjeldus</th>
            <th class="num">Plaanis</th>
            <th class="num">Tegelik</th>
            <th><span class="visually-hidden">Kustuta</span></th>
          </tr>
        </thead>
        <tbody v-for="category in shownCategories" :key="category.category">
          <tr class="category-row">
            <td>{{ categoryLabel(category.category) }}</td>
            <td class="num">{{ formatEuro(category.plannedCents) }}</td>
            <td class="num">{{ formatEuro(category.actualCents) }}</td>
            <td></td>
          </tr>
          <tr v-for="line in category.lines" :key="line.lineId">
            <td class="line-description">
              {{ line.description }}
              <span v-if="line.source === 'AI'" class="ai-badge" title="Abilise ettepanek">AI</span>
            </td>
            <td class="num">
              <input v-model="amounts[line.lineId].planned" class="input-compact amount-input" inputmode="decimal"
                     :aria-label="'Plaanis: ' + line.description" :disabled="!editable" @change="saveLine(line)">
            </td>
            <td class="num">
              <input v-model="amounts[line.lineId].actual" class="input-compact amount-input" inputmode="decimal" placeholder="—"
                     :aria-label="'Tegelik: ' + line.description" :disabled="!editable" @change="saveLine(line)">
            </td>
            <td class="num">
              <button v-if="editable" type="button" class="remove-line" :aria-label="'Kustuta rida: ' + line.description"
                      :disabled="isBusy" @click="deleteLine(line)">×</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <form v-if="editable" class="new-line" novalidate @submit.prevent="addLine">
      <label class="field">
        Kategooria
        <select v-model="newLine.category" class="input-compact">
          <option v-for="(label, category) in categories" :key="category" :value="category">{{ label }}</option>
        </select>
      </label>
      <label class="field field--wide">
        Kirjeldus
        <input v-model.trim="newLine.description" class="input-compact" maxlength="200" placeholder="nt grillvorstid 30 tk">
      </label>
      <label class="field field--amount">
        Plaanis (€)
        <input v-model="newLine.planned" class="input-compact" inputmode="decimal" placeholder="45,00">
      </label>
      <button type="submit" class="btn btn-secondary" :disabled="isBusy">Lisa rida</button>
    </form>
    <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
  </section>
</template>

<script>
import AdminEventService from '@/api-services/AdminEventService'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { BUDGET_CATEGORIES } from '@/utils/eventFees'
import { centsToEuroInput, formatEuro, parseEuroInput } from '@/utils/format'

const MAX_LINE_CENTS = 1000000

export default {
  name: 'EventBudget',
  props: {
    eventId: {
      type: Number,
      required: true
    },
    budget: {
      type: Object,
      required: true
    },
    // A cancelled event's budget cannot change (148), nor without the right to change events
    editable: {
      type: Boolean,
      default: true
    }
  },
  // Every change answers with the whole budget
  emits: ['event-budget-changed'],
  data() {
    return {
      categories: BUDGET_CATEGORIES,
      amounts: this.amountsOf(this.budget),
      newLine: { category: 'DRINKS', description: '', planned: '' },
      isBusy: false,
      errorMessage: ''
    }
  },
  computed: {
    shownCategories() {
      return this.budget.categories.filter(category => category.lines.length > 0)
    },
    isEmpty() {
      return this.shownCategories.length === 0
    },
    stats() {
      const budget = this.budget
      return [
        { label: 'Kulud plaanis', value: formatEuro(budget.plannedCents), valueClass: '' },
        { label: 'Kulud tegelikult', value: formatEuro(budget.actualCents), valueClass: '' },
        { label: 'Tulu osalustasudest', value: formatEuro(budget.feeIncomeCents), valueClass: 'text-prepaid' },
        { label: 'Tulemus (plaan)', value: formatEuro(budget.plannedResultCents), valueClass: budget.plannedResultCents < 0 ? 'text-debt' : 'text-prepaid' },
        { label: 'Tulemus (tegelik)', value: formatEuro(budget.actualResultCents), valueClass: budget.actualResultCents < 0 ? 'text-debt' : 'text-prepaid' }
      ]
    }
  },
  watch: {
    budget(budget) {
      this.amounts = this.amountsOf(budget)
    }
  },
  methods: {
    addLine() {
      const plannedCents = parseEuroInput(this.newLine.planned)
      if (this.newLine.description === '') {
        this.errorMessage = 'Kirjuta, mis see on.'
        return
      }
      if (plannedCents === null || plannedCents > MAX_LINE_CENTS) {
        this.errorMessage = 'Sisesta plaanitud summa eurodes, nt 45,00.'
        return
      }
      const line = { category: this.newLine.category, description: this.newLine.description, plannedCents: plannedCents, actualCents: null, note: null, source: 'MANUAL' }
      this.run(AdminEventService.addBudgetLine(this.eventId, line), () => this.newLine = { ...this.newLine, description: '', planned: '' })
    },
    // Saved when a field is left; an empty actual amount means "not bought yet"
    saveLine(line) {
      const entry = this.amounts[line.lineId]
      const plannedCents = parseEuroInput(entry.planned)
      const actualCents = entry.actual.trim() === '' ? null : parseEuroInput(entry.actual)
      if (plannedCents === null || (entry.actual.trim() !== '' && actualCents === null)) {
        this.errorMessage = 'Summa eurodes, nt 45,00 (tegeliku võib jätta tühjaks).'
        return
      }
      this.run(AdminEventService.updateBudgetLine(this.eventId, line.lineId,
        { category: line.category, description: line.description, plannedCents: plannedCents, actualCents: actualCents, note: line.note }))
    },
    deleteLine(line) {
      this.run(AdminEventService.deleteBudgetLine(this.eventId, line.lineId))
    },
    run(request, onSuccess = () => {}) {
      this.isBusy = true
      this.errorMessage = ''
      request
        .then(response => {
          onSuccess()
          this.$emit('event-budget-changed', response.data)
        })
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isBusy = false)
    },
    categoryLabel(category) {
      return BUDGET_CATEGORIES[category]
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    amountsOf(budget) {
      const lines = budget.categories.flatMap(category => category.lines)
      return Object.fromEntries(lines.map(line => [line.lineId,
        { planned: centsToEuroInput(line.plannedCents), actual: line.actualCents === null ? '' : centsToEuroInput(line.actualCents) }]))
    }
  }
}
</script>

<style scoped>
.budget {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.budget h2 {
  font-size: 19px;
}

.stats {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px;
}

.stat {
  padding: 12px;
  display: flex;
  flex-direction: column;
  border-radius: var(--radius-md);
  background: var(--color-surface-raised);
  font-size: 14px;
}

.stat-value {
  font-size: 20px;
  font-weight: 700;
}

.hint {
  font-size: 14px;
}

.data-table {
  min-width: 520px;
}

.category-row td {
  background: var(--color-surface-raised);
  font-weight: 700;
}

.line-description {
  padding-left: 24px;
}

.ai-badge {
  margin-left: 6px;
  padding: 1px 6px;
  border-radius: 6px;
  border: 1px solid var(--color-gold);
  color: var(--color-gold);
  font-size: 12px;
  font-weight: 700;
}

.amount-input {
  width: 110px;
  text-align: right;
}

.remove-line {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text-muted);
  font-size: 18px;
}

.new-line {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 10px;
}

.new-line .input-compact {
  width: 100%;
}

.field {
  flex: 1 1 150px;
}

.field--wide {
  flex: 3 1 240px;
}

.field--amount {
  flex: 0 1 130px;
}
</style>
