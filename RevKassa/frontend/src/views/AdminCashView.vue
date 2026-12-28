<template>
  <main class="admin-page cash-page">
    <h1>Kassa</h1>
    <p class="text-muted">
      Sularahaostud lähevad siia, mitte liikme saldole. Kui viid raha panka, paned vahetusraha juurde või loed kassa
      üle, märgi see siia – nii näitab jääk alati, palju kastis peaks olema.
    </p>

    <p v-if="isLoading && !cash" class="text-muted" role="status">Laen…</p>
    <div v-else-if="loadError" class="alert-danger load-error" role="alert">
      <span>{{ loadError }}</span>
      <button type="button" class="btn btn-secondary" @click="load(0)">Proovi uuesti</button>
    </div>

    <template v-else-if="cash">
      <div class="balance-card">
        <span class="text-muted">Kassas peaks olema</span>
        <span class="balance-value">{{ formatEuro(cash.balanceCents) }}</span>
      </div>

      <section v-if="canEdit" class="card action-card" aria-labelledby="action-title">
        <h2 id="action-title">Märgi kassa muutus</h2>
        <div class="action-switch" role="radiogroup" aria-label="Mis juhtus?">
          <button v-for="(option, action) in actions" :key="action" type="button" role="radio" class="chip"
                  :class="{ 'chip--active': form.action === action }" :aria-checked="form.action === action"
                  @click="chooseAction(action)">{{ option.label }}</button>
        </div>
        <form class="action-form" novalidate @submit.prevent="save">
          <label class="field field--amount">
            {{ actions[form.action].amountLabel }}
            <input v-model="form.amount" class="input-compact" inputmode="decimal" placeholder="0,00"
                   :aria-invalid="invalidField === 'amount'">
          </label>
          <label class="field field--note">
            Märkus
            <input v-model.trim="form.note" class="input-compact" maxlength="300" :placeholder="actions[form.action].notePlaceholder"
                   :aria-invalid="invalidField === 'note'">
          </label>
          <button type="submit" class="btn btn-primary" :disabled="isSaving">Salvesta</button>
        </form>
        <p v-if="countDifferenceText" class="text-muted">{{ countDifferenceText }}</p>
        <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
        <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
      </section>

      <section class="list-section" aria-labelledby="movements-title">
        <h2 id="movements-title">Liikumised</h2>
        <p v-if="cash.movements.length === 0" class="card text-muted">Kassas pole veel liikumisi.</p>
        <div v-else class="table-card">
          <table class="data-table">
            <thead>
              <tr>
                <th>Aeg</th>
                <th>Mis</th>
                <th>Kes</th>
                <th class="num">Summa</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="movement in cash.movements" :key="movement.movementId">
                <td class="nowrap">{{ formatDate(movement.createdAt) }}</td>
                <td>
                  {{ typeLabel(movement.type) }}<template v-if="movement.note"> · <span class="text-muted">{{ movement.note }}</span></template>
                </td>
                <td>
                  <AdminLink v-if="movement.buyerId" :to="{ name: 'admin-member', params: { id: movement.buyerId } }">
                    {{ movement.buyerName }}
                  </AdminLink>
                  <template v-else>{{ movement.createdByName }}</template>
                </td>
                <td class="num nowrap" :class="movement.amountCents < 0 ? 'text-debt' : 'text-prepaid'">{{ signedEuro(movement.amountCents) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <button v-if="hasNext" type="button" class="btn btn-secondary" :disabled="isLoading" @click="load(page + 1)">Näita vanemaid</button>
      </section>
    </template>
  </main>
</template>

<script>
import AdminCashService from '@/api-services/AdminCashService'
import AdminLink from '@/components/common/AdminLink.vue'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro, parseEuroInput } from '@/utils/format'

const MAX_CENTS = 100000000

const ACTIONS = {
  WITHDRAWAL: { label: 'Viisin panka', amountLabel: 'Summa (€)', notePlaceholder: 'nt viidud panka, kviitung 12', done: 'Väljavõtt märgitud.' },
  DEPOSIT: { label: 'Panin juurde', amountLabel: 'Summa (€)', notePlaceholder: 'nt vahetusraha', done: 'Sissemakse märgitud.' },
  COUNT: { label: 'Lugesin üle', amountLabel: 'Kastis loetud (€)', notePlaceholder: 'nt õhtune loendus', done: 'Loendus märgitud.' }
}

const TYPE_LABELS = {
  SALE: 'Sularahaost',
  SALE_REVERSAL: 'Tühistatud sularahaost',
  WITHDRAWAL: 'Viidud panka',
  DEPOSIT: 'Pandud juurde',
  CORRECTION: 'Loenduse vahe'
}

export default {
  name: 'AdminCashView',
  components: { AdminLink },
  data() {
    return {
      canEdit: canEdit('CASH'),
      cash: null,
      page: 0,
      hasNext: false,
      isLoading: false,
      loadError: '',
      actions: ACTIONS,
      form: { action: 'WITHDRAWAL', amount: '', note: '' },
      invalidField: '',
      isSaving: false,
      successMessage: '',
      errorMessage: ''
    }
  },
  computed: {
    // "Kastis on 2,50 € vähem, kui peaks" before saving a count
    countDifferenceText() {
      const counted = parseEuroInput(this.form.amount)
      if (this.form.action !== 'COUNT' || counted === null || this.form.amount === '') {
        return ''
      }
      const difference = counted - this.cash.balanceCents
      if (difference === 0) {
        return 'Klapib: kastis on täpselt nii palju, kui peab.'
      }
      return 'Kastis on ' + formatEuro(Math.abs(difference)) + (difference < 0 ? ' vähem' : ' rohkem') + ', kui peaks.'
    }
  },
  methods: {
    load(page) {
      this.isLoading = true
      AdminCashService.getCash(page)
        .then(response => this.showPage(response.data))
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    // A later page is added below the rows already shown
    showPage(cashPage) {
      const movements = cashPage.page === 0 ? cashPage.movements : [...this.cash.movements, ...cashPage.movements]
      this.cash = { balanceCents: cashPage.balanceCents, movements: movements }
      this.page = cashPage.page
      this.hasNext = cashPage.hasNext
      this.loadError = ''
    },
    chooseAction(action) {
      this.form.action = action
      this.invalidField = ''
      this.errorMessage = ''
      this.successMessage = ''
    },
    save() {
      this.successMessage = ''
      this.errorMessage = this.findProblem()
      if (this.errorMessage) {
        return
      }
      this.isSaving = true
      const action = this.form.action
      AdminCashService.addMovement({ action: action, amountCents: parseEuroInput(this.form.amount), note: this.form.note })
        .then(response => {
          this.showPage(response.data)
          this.form = { action: action, amount: '', note: '' }
          this.successMessage = ACTIONS[action].done
        })
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isSaving = false)
    },
    findProblem() {
      const cents = parseEuroInput(this.form.amount)
      const mustBePositive = this.form.action !== 'COUNT'
      if (this.form.amount === '' || cents === null || cents > MAX_CENTS || (mustBePositive && cents === 0)) {
        this.invalidField = 'amount'
        return 'Sisesta summa eurodes, nt 50,00.'
      }
      if (this.form.action === 'WITHDRAWAL' && cents > this.cash.balanceCents) {
        this.invalidField = 'amount'
        return 'Kassas pole nii palju raha. Kui kastis on rohkem, loe kassa enne üle.'
      }
      if (this.form.note === '') {
        this.invalidField = 'note'
        return 'Kirjuta märkus: mis juhtus?'
      }
      this.invalidField = ''
      return ''
    },
    typeLabel(type) {
      return TYPE_LABELS[type] || type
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
    this.load(0)
  }
}
</script>

<style scoped>
.cash-page {
  max-width: 980px;
}

.back-link {
  font-weight: 600;
}

.load-error {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.balance-card {
  padding: 18px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
}

.balance-value {
  font-family: var(--font-display);
  font-size: 40px;
  font-weight: 700;
  line-height: 1.1;
}

.action-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.action-card h2,
.list-section h2 {
  font-size: 19px;
}

.action-switch {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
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

.action-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 10px;
}

.action-form .input-compact {
  width: 100%;
}

.field--amount {
  flex: 0 1 170px;
}

.field--note {
  flex: 1 1 240px;
}

.list-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.nowrap {
  white-space: nowrap;
}
</style>
