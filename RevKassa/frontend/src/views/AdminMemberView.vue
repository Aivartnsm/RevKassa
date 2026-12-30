<template>
  <main class="admin-page member-page">
    <router-link :to="{ name: 'admin-members' }" class="back-link">‹ Liikmed</router-link>

    <p v-if="isLoading && !member" class="text-muted" role="status">Laen liiget…</p>
    <p v-else-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <template v-else-if="member">
      <div>
        <h1>{{ member.displayName }}</h1>
        <p class="text-muted">
          {{ roleLabel(member.role) }} · {{ member.levelName }} · {{ member.homeCityName }} · {{ member.active ? 'Aktiivne' : 'Mitteaktiivne' }} · {{ member.email || 'e-post puudub' }}
          {{ formerLabel ? '· ' + formerLabel : '' }}
          <template v-if="!canManage">
            {{ member.flatFeeClub ? '· 30-klubi' : '' }}
          </template>
        </p>
      </div>

      <div class="balance-card" :class="member.balanceCents < 0 ? 'balance-card--debt' : 'balance-card--prepaid'">
        <span class="text-muted">{{ member.balanceCents < 0 ? 'Võlg' : 'Ettemaks' }}{{ cityLabel }}</span>
        <span class="balance-amount">{{ formatEuro(Math.abs(member.balanceCents)) }}</span>
      </div>

      <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
      <div v-if="isConflict" class="alert-danger conflict" role="alert">
        <span>Keegi muutis liiget vahepeal. Laadi uuesti ja tee muudatus siis.</span>
        <button type="button" class="btn btn-secondary" @click="loadMember">Laadi uuesti</button>
      </div>
      <p v-else-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>

      <p v-if="canEdit && !canManage" class="card text-muted">Sellel liikmel on admini õigusi: tema andmeid, PIN-i ja parooli linki saab muuta ainult admin.</p>
      <div v-if="canManage" class="quick-actions">
        <button type="button" class="btn btn-secondary" :disabled="isBusy" @click="resetPin">Uus PIN</button>
        <button v-if="member.active && member.email" type="button" class="btn btn-secondary" :disabled="isBusy" @click="sendInvite">
          {{ member.passwordSet ? 'Saada parooli link' : 'Saada kutse uuesti' }}
        </button>
        <span v-if="!member.email" class="text-muted password-note">E-post puudub: liige saab sisse ainult tahvlis, kui tal on PIN.</span>
        <span v-else-if="!member.passwordSet" class="text-muted password-note">Parool määramata: liige logib sisse ainult PIN-iga.</span>
      </div>

      <section v-if="canManage" class="card section" aria-labelledby="edit-title">
        <h2 id="edit-title">Muuda andmeid</h2>
        <MemberForm :member="member" :levels="levels" :cities="cities" :can-cancel="false" save-label="Salvesta andmed" :is-saving="isBusy"
                    :error-message="editError.message" :server-invalid-field="editError.field" @event-save="updateMember" />
      </section>

      <section v-else-if="treasurerFacts.length > 0" class="card section" aria-labelledby="treasurer-title">
        <h2 id="treasurer-title">Laekur</h2>
        <dl class="facts">
          <div v-for="fact in treasurerFacts" :key="fact.label" class="fact">
            <dt class="text-muted">{{ fact.label }}</dt>
            <dd>{{ fact.text }}</dd>
          </div>
        </dl>
      </section>

      <section v-if="isAdmin" class="card section" aria-labelledby="roles-title">
        <h2 id="roles-title">Rollid</h2>
        <MemberRolesForm :member="member" @event-saved="setRoles" />
      </section>

      <section v-if="canEdit" class="card section" aria-labelledby="adjust-title">
        <h2 id="adjust-title">Korrigeeri saldot{{ cityLabel }}</h2>
        <form class="adjust-form" novalidate @submit.prevent="addAdjustment">
          <label class="field field--amount">
            Summa (€, miinusega tasu)
            <input v-model="adjustment.amount" class="input-compact" inputmode="decimal" placeholder="-5,00"
                   :aria-invalid="adjustment.invalidField === 'amount'">
          </label>
          <label class="field field--note">
            Põhjus (kohustuslik, liige näeb seda)
            <input v-model.trim="adjustment.note" class="input-compact" maxlength="500" placeholder="nt võttis 2 õlut märkimata"
                   :aria-invalid="adjustment.invalidField === 'note'">
          </label>
          <button type="submit" class="btn btn-secondary btn-adjust" :disabled="isBusy">Salvesta</button>
          <p v-if="adjustment.error" class="form-error form-message" role="alert">{{ adjustment.error }}</p>
        </form>
      </section>

      <section class="card section" aria-labelledby="purchases-title">
        <h2 id="purchases-title">Ostud{{ cityLabel }}</h2>
        <p v-if="isAdmin" class="text-muted hint">
          Admin saab ostu tühistada igal ajal. Ost märgitakse tühistatuks, summa tagastatakse saldole ja joogid lattu –
          midagi ei kustutata.
        </p>
        <p v-if="purchases.length === 0 && !isLoadingPurchases" class="text-muted">Oste pole.</p>
        <ul class="purchase-list">
          <li v-for="purchase in purchases" :key="purchase.purchaseId" class="purchase-row">
            <div class="purchase-main">
              <span class="purchase-lines">{{ linesText(purchase) }}</span>
              <span class="purchase-total">{{ formatEuro(purchase.totalCents) }}</span>
            </div>
            <div class="purchase-meta">
              <span class="text-muted">
                {{ formatDate(purchase.createdAt) }} ·
                <StatusPill v-if="purchase.paymentMethod === 'CASH'" label="Sularaha" tone="brand" />
                <StatusPill v-if="purchase.status === 'REVERSED'" label="Tühistatud" tone="muted" />
                <StatusPill v-else label="Tehtud" tone="neutral" />
                <template v-if="purchase.reversedAt"> {{ formatDate(purchase.reversedAt) }} · {{ purchase.reversedByName }}</template>
              </span>
              <template v-if="isAdmin && purchase.status === 'COMPLETED'">
                <span v-if="confirmingPurchaseId === purchase.purchaseId" class="confirm-undo">
                  <span>Tühistada?</span>
                  <button type="button" class="btn btn-secondary btn-small" @click="confirmingPurchaseId = null">Loobu</button>
                  <button type="button" class="btn btn-danger btn-small" :disabled="isBusy" @click="undoPurchase(purchase)">Tühista ost</button>
                </span>
                <button v-else type="button" class="btn btn-secondary btn-small" @click="confirmingPurchaseId = purchase.purchaseId">
                  Tühista ost
                </button>
              </template>
            </div>
          </li>
        </ul>
        <button v-if="hasMorePurchases" type="button" class="btn btn-secondary" :disabled="isLoadingPurchases"
                @click="loadPurchases(purchasePage + 1)">Laadi veel</button>
      </section>

      <section v-if="canViewInvoices" class="card section" aria-labelledby="invoices-title">
        <h2 id="invoices-title">Arved{{ cityLabel }}</h2>
        <p v-if="invoices.length === 0" class="text-muted">Arveid pole saadetud.</p>
        <InvoiceList :invoices="invoices" :show-member="false" @event-updated="replaceInvoice" />
        <button v-if="hasMoreInvoices" type="button" class="btn btn-secondary" @click="loadInvoices(invoicePage + 1)">Laadi veel</button>
      </section>
    </template>

    <NewPinModal v-if="shownPin" :member-name="member.displayName" :pin="shownPin" @event-close="shownPin = null" />
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminLevelService from '@/api-services/AdminLevelService'
import AdminInvoiceService from '@/api-services/AdminInvoiceService'
import AdminMemberService from '@/api-services/AdminMemberService'
import PurchaseService from '@/api-services/PurchaseService'
import StatusPill from '@/components/common/StatusPill.vue'
import MemberForm from '@/components/forms/MemberForm.vue'
import MemberRolesForm from '@/components/forms/MemberRolesForm.vue'
import NewPinModal from '@/components/modals/NewPinModal.vue'
import InvoiceList from '@/components/tables/InvoiceList.vue'
import { adminCityLabel } from '@/utils/adminCity'
import { canEdit, canManageMember, canView, isAdmin } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro, parseSignedEuroInput } from '@/utils/format'
import { formerLabel, treasurerFacts } from '@/utils/memberTreasurer'
import { memberErrorFor, purchaseLinesText, ROLE_LABELS } from '@/utils/members'

const INVALID_DATA_IN_FIELDS = 103
const MAX_ADJUSTMENT_CENTS = 10000000

export default {
  name: 'AdminMemberView',
  components: { InvoiceList, MemberForm, MemberRolesForm, NewPinModal, StatusPill },
  data() {
    return {
      member: null,
      // Only an admin gives roles and undoes another member's purchase
      isAdmin: isAdmin(),
      canEdit: canEdit('MEMBERS'),
      canViewInvoices: canView('INVOICES'),
      levels: [],
      cities: [],
      isLoading: false,
      loadError: '',
      isBusy: false,
      pageError: '',
      isConflict: false,
      successMessage: '',
      editError: { message: '', field: '' },
      adjustment: { amount: '', note: '', error: '', invalidField: '' },
      purchases: [],
      purchasePage: 0,
      hasMorePurchases: false,
      isLoadingPurchases: false,
      confirmingPurchaseId: null,
      invoices: [],
      invoicePage: 0,
      hasMoreInvoices: false,
      shownPin: null
    }
  },
  computed: {
    memberId() {
      return Number(this.$route.params.id)
    },
    canManage() {
      return canManageMember(this.member)
    },
    formerLabel() {
      return formerLabel(this.member)
    },
    // For someone who may only look; the others see them in the form
    treasurerFacts() {
      return treasurerFacts(this.member.treasurer)
    },
    // The balance, purchases and invoices are those of the city chosen in the menu
    cityLabel() {
      return adminCityLabel(this.cities)
    }
  },
  methods: {
    // There is no single-member endpoint: the admin list is small, take the member from it
    loadMember() {
      this.isLoading = true
      this.isConflict = false
      return Promise.all([AdminMemberService.getMembers(), AdminLevelService.getLevels(), AdminCityService.getCities()])
        .then(([members, levels, cities]) => {
          this.levels = levels.data
          this.cities = cities.data
          this.member = members.data.find(member => member.memberId === this.memberId) || null
          this.loadError = this.member === null ? 'Sellist liiget ei leitud.' : ''
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    loadPurchases(page) {
      this.isLoadingPurchases = true
      AdminMemberService.getPurchases(this.memberId, page)
        .then(response => {
          this.purchases = page === 0 ? response.data.purchases : [...this.purchases, ...response.data.purchases]
          this.purchasePage = response.data.page
          this.hasMorePurchases = response.data.hasMore
        })
        .catch(error => this.pageError = getErrorMessageFor(error))
        .finally(() => this.isLoadingPurchases = false)
    },
    loadInvoices(page) {
      AdminInvoiceService.getInvoices(page, this.memberId)
        .then(response => {
          this.invoices = page === 0 ? response.data.invoices : [...this.invoices, ...response.data.invoices]
          this.invoicePage = response.data.page
          this.hasMoreInvoices = response.data.hasMore
        })
        .catch(error => this.pageError = getErrorMessageFor(error))
    },
    replaceInvoice(updated) {
      this.invoices = this.invoices.map(invoice => (invoice.invoiceId === updated.invoiceId ? updated : invoice))
    },
    updateMember(memberRequest) {
      this.startAction()
      AdminMemberService.updateMember(this.member.memberId, memberRequest)
        .then(response => {
          this.member = response.data
          this.successMessage = 'Andmed salvestatud.'
        })
        .catch(error => {
          const shown = memberErrorFor(error)
          this.isConflict = shown.isConflict
          this.editError = shown.isConflict ? { message: '', field: '' } : shown
        })
        .finally(() => this.isBusy = false)
    },
    // Only the roles are replaced: a new member object would empty what is typed in the edit form
    setRoles(updated) {
      this.member.roles = updated.roles
    },
    // The PIN changes the member's version: loaded again so the edit form stays valid
    resetPin() {
      this.startAction()
      AdminMemberService.resetPin(this.member.memberId)
        .then(response => {
          this.shownPin = response.data.pin
          return this.loadMember()
        })
        .catch(error => this.pageError = this.messageFor(error))
        .finally(() => this.isBusy = false)
    },
    sendInvite() {
      this.startAction()
      AdminMemberService.sendInvite(this.member.memberId)
        .then(() => this.successMessage = 'Parooli link saadeti aadressile ' + this.member.email + '. Vanad lingid ei kehti enam.')
        .catch(error => this.pageError = this.messageFor(error))
        .finally(() => this.isBusy = false)
    },
    addAdjustment() {
      const amountCents = parseSignedEuroInput(this.adjustment.amount)
      const problem = this.findAdjustmentProblem(amountCents)
      this.adjustment.invalidField = problem ? problem.field : ''
      this.adjustment.error = problem ? problem.message : ''
      if (problem) {
        return
      }
      this.startAction()
      AdminMemberService.addAdjustment(this.member.memberId, { amountCents: amountCents, note: this.adjustment.note })
        .then(() => {
          this.successMessage = 'Saldo korrigeeritud: ' + (amountCents > 0 ? '+' : '') + formatEuro(amountCents) + '.'
          this.adjustment = { amount: '', note: '', error: '', invalidField: '' }
          return this.loadMember()
        })
        .catch(error => this.handleAdjustmentError(error))
        .finally(() => this.isBusy = false)
    },
    undoPurchase(purchase) {
      this.startAction()
      PurchaseService.undoPurchase(purchase.purchaseId)
        .then(() => {
          this.successMessage = 'Ost tühistatud: ' + formatEuro(purchase.totalCents) + ' tagastati saldole.'
          this.confirmingPurchaseId = null
          this.loadPurchases(0)
          return this.loadMember()
        })
        .catch(error => this.pageError = this.messageFor(error))
        .finally(() => this.isBusy = false)
    },
    findAdjustmentProblem(amountCents) {
      if (amountCents === null || Math.abs(amountCents) > MAX_ADJUSTMENT_CENTS) {
        return { field: 'amount', message: 'Sisesta summa eurodes, nt -5,00 (tasu) või 5,00 (tagastus).' }
      }
      if (amountCents === 0) {
        return { field: 'amount', message: 'Summa ei tohi olla 0.' }
      }
      if (this.adjustment.note === '') {
        return { field: 'note', message: 'Kirjuta põhjus: liige näeb seda oma ajaloos.' }
      }
      return null
    },
    // The server reports a 0 amount in the field "amountCentsNotZero"
    handleAdjustmentError(error) {
      const apiError = (error.response && error.response.data) || {}
      if (apiError.errorCode === INVALID_DATA_IN_FIELDS && apiError.fieldErrors && apiError.fieldErrors.amountCentsNotZero) {
        this.adjustment.invalidField = 'amount'
        this.adjustment.error = 'Summa ei tohi olla 0.'
        return
      }
      this.adjustment.error = this.messageFor(error)
    },
    startAction() {
      this.isBusy = true
      this.successMessage = ''
      this.pageError = ''
      this.isConflict = false
      this.editError = { message: '', field: '' }
    },
    linesText(purchase) {
      return purchaseLinesText(purchase.lines)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    },
    roleLabel(role) {
      return ROLE_LABELS[role] || role
    },
    messageFor(error) {
      return error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error)
    }
  },
  beforeMount() {
    this.loadMember()
    this.loadPurchases(0)
    if (this.canViewInvoices) {
      this.loadInvoices(0)
    }
  }
}
</script>

<style scoped>
.member-page {
  max-width: 820px;
}

.back-link {
  align-self: flex-start;
  min-height: var(--touch-min);
  display: inline-flex;
  align-items: center;
  text-decoration: none;
}

.balance-card {
  padding: 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
}

.balance-card--debt {
  border-color: var(--color-debt);
}

.balance-card--debt .balance-amount {
  color: var(--color-debt);
}

.balance-card--prepaid .balance-amount {
  color: var(--color-prepaid);
}

.balance-amount {
  font-family: var(--font-display);
  font-size: 34px;
  font-weight: 700;
}

.conflict {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.quick-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.password-note {
  font-size: 14px;
}

.section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.section h2 {
  font-size: 20px;
}

.facts {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.fact {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 14px;
}

.fact dt {
  flex: 0 0 190px;
}

.fact dd {
  flex: 1 1 200px;
  margin: 0;
  overflow-wrap: anywhere;
  white-space: pre-line;
}

.hint {
  font-size: 14px;
}

.adjust-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
}

.adjust-form .input-compact {
  width: 100%;
}

.field--amount {
  flex: 0 1 180px;
}

.field--note {
  flex: 3 1 260px;
}

.form-message {
  flex: 1 1 100%;
  font-size: 14px;
}

.purchase-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
}

.purchase-row {
  padding: 10px 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  border-bottom: 1px solid var(--color-line);
}

.purchase-row:last-child {
  border-bottom: 0;
}

.purchase-main,
.purchase-meta {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.purchase-lines {
  font-weight: 600;
}

.purchase-total {
  font-weight: 700;
}

.purchase-meta {
  font-size: 14px;
}

.confirm-undo {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}

@media (max-width: 767px) {
  .field--amount,
  .field--note,
  .btn-adjust {
    flex: 1 1 100%;
  }
}
</style>
