<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Laekumised{{ cityLabel }}</h1>
      <div v-if="canEdit" class="page-actions">
        <button type="button" class="btn btn-secondary" :aria-expanded="isSourcesOpen" @click="isSourcesOpen = !isSourcesOpen">Allikad</button>
        <button v-if="!isAddOpen" type="button" class="btn btn-primary btn-header" @click="openAddForm">Lisa laekumine</button>
      </div>
    </div>

    <ReceiptSourcesPanel v-if="isSourcesOpen" :sources="sources" @event-changed="loadSources" @event-close="isSourcesOpen = false" />

    <section v-if="isAddOpen" class="panel" aria-labelledby="add-title">
      <div class="add-header">
        <h2 id="add-title" class="panel-title">Lisa laekumine{{ cityLabel }}</h2>
        <span v-if="entered.count > 0" class="entered" role="status">{{ enteredText }}</span>
      </div>
      <ReceiptForm ref="addForm" :member-id="addMemberId" :members="members" :sources="sources" :duplicates="duplicates" :is-saving="isSaving" :error-message="addError"
                   @event-save="addReceipt" @event-changed="duplicates = []" @event-cancel="isAddOpen = false" />
    </section>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>

    <form class="filters card" role="search" aria-label="Laekumiste filtrid" @submit.prevent>
      <label class="field">
        Liige
        <select v-model="filters.payer" class="input-compact">
          <option value="">Kõik</option>
          <option :value="unknownPayer">Maksja teadmata</option>
          <option v-for="member in sortedMembers" :key="member.memberId" :value="member.memberId">{{ nameOf(member) }}</option>
        </select>
      </label>
      <label class="field">
        Kuu
        <input v-model="filters.month" class="input-compact" type="month" placeholder="aaaa-kk">
      </label>
      <label class="field">
        Staatus
        <select v-model="filters.status" class="input-compact">
          <option value="">Kõik</option>
          <option v-for="(status, value) in statuses" :key="value" :value="value">{{ status.label }}</option>
        </select>
      </label>
      <label class="field">
        Allikas
        <select v-model="filters.source" class="input-compact">
          <option value="">Kõik</option>
          <option v-for="source in filterSources" :key="source" :value="source">{{ source }}</option>
        </select>
      </label>
      <label class="field field--search">
        Otsing
        <input v-model="searchText" class="input-compact" type="search" maxlength="100" placeholder="nimi, mis, kommentaar…">
      </label>
      <button v-if="hasFilters" type="button" class="btn btn-secondary" @click="clearFilters">Tühjenda</button>
    </form>

    <p class="text-muted hint">
      Maksete lehel kinnitatud maksed on siin juba olemas. Laekumine katab ka baari oste, seega võib ettemaks olla väiksem kui tabelis.
    </p>

    <p v-if="isLoading && receipts.length === 0" class="text-muted" role="status">Laen laekumisi…</p>
    <p v-else-if="!isLoading && !loadError && receipts.length === 0" class="card text-muted">Selliseid laekumisi pole.</p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <ReceiptsList v-if="receipts.length > 0" :class="{ 'is-loading': isLoading }" :receipts="receipts" :sort="filters.sort"
                  :descending="filters.descending" :can-edit="canEdit" :editing-id="editingId" @event-sort="changeSort"
                  @event-edit="openEditForm" @event-delete="askToDelete">
      <template #edit="{ receipt }">
        <ReceiptForm :key="receipt.receiptId + '-' + receipt.version" :receipt="receipt" :members="members" :sources="sources"
                     :cities="editableCities" :is-saving="isSaving" :error-message="editError" @event-save="updateReceipt(receipt, $event)"
                     @event-cancel="editingId = null" />
      </template>
    </ReceiptsList>
    <button v-if="hasNext" type="button" class="btn btn-secondary more" :disabled="isLoading" @click="load(page + 1)">Laadi veel</button>

    <ConfirmModal v-if="receiptToDelete" title="Kustutada laekumine?" :text="deleteText" confirm-label="Kustuta laekumine" is-danger
                  :is-busy="isSaving" @event-confirm="deleteReceipt" @event-cancel="receiptToDelete = null" />
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminMemberService from '@/api-services/AdminMemberService'
import AdminReceiptService from '@/api-services/AdminReceiptService'
import ReceiptForm from '@/components/forms/ReceiptForm.vue'
import ReceiptSourcesPanel from '@/components/forms/ReceiptSourcesPanel.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import ReceiptsList from '@/components/tables/ReceiptsList.vue'
import { adminCityLabel, getAdminCityId } from '@/utils/adminCity'
import { canEdit } from '@/utils/adminRights'
import { nextSort } from '@/utils/claims'
import { memberIdFromQuery } from '@/utils/debts'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro, plural } from '@/utils/format'
import { byPickerName, pickerName } from '@/utils/memberPicker'
import { findDuplicates, monthsToCheck, payerName, RECEIPT_STATUSES, receiptParams, UNKNOWN_PAYER } from '@/utils/receipts'

const HTTP_CONFLICT = 409
// Wait this long after the last key before searching
const SEARCH_DELAY_MS = 350
const NO_FILTERS = { payer: '', month: '', status: '', source: '', search: '' }

export default {
  name: 'AdminReceiptsView',
  components: { ConfirmModal, ReceiptForm, ReceiptSourcesPanel, ReceiptsList },
  data() {
    // The page "Võlad" links here to add a receipt of one member
    const addMemberId = canEdit('RECEIPTS') ? memberIdFromQuery(this.$route.query.add) : null
    return {
      canEdit: canEdit('RECEIPTS'),
      statuses: RECEIPT_STATUSES,
      unknownPayer: UNKNOWN_PAYER,
      filters: { ...NO_FILTERS, payer: addMemberId || '', sort: '', descending: false },
      searchText: '',
      searchTimerId: null,
      members: [],
      cities: [],
      sources: [],
      receipts: [],
      page: 0,
      hasNext: false,
      isLoading: false,
      loadError: '',
      // Only the answer to the latest request is shown
      requestNumber: 0,
      successMessage: '',
      pageError: '',
      isSourcesOpen: false,
      isAddOpen: addMemberId !== null,
      addMemberId: addMemberId,
      // What was entered since the form was opened, to compare with the bank statement
      entered: { count: 0, totalCents: 0 },
      duplicates: [],
      addError: '',
      editingId: null,
      editError: '',
      receiptToDelete: null,
      isSaving: false
    }
  },
  computed: {
    cityLabel() {
      return adminCityLabel(this.cities)
    },
    sortedMembers() {
      return [...this.members].sort(byPickerName)
    },
    // Also the sources outside the list: corrections and imported rows
    filterSources() {
      const names = [...this.sources.map(source => source.name), ...this.receipts.map(receipt => receipt.source), this.filters.source]
      return [...new Set(names.filter(Boolean))].sort((first, second) => first.localeCompare(second, 'et'))
    },
    hasFilters() {
      return this.searchText !== '' || Object.keys(NO_FILTERS).some(name => this.filters[name] !== '')
    },
    // Moving a receipt needs the right to edit in the other city too
    editableCities() {
      return this.cities.filter(city => canEdit('RECEIPTS', city.cityId))
    },
    enteredText() {
      return 'Sisestatud ' + plural(this.entered.count, 'laekumine', 'laekumist') + ' · ' + formatEuro(this.entered.totalCents)
    },
    deleteText() {
      const receipt = this.receiptToDelete
      return payerName(receipt) + ', ' + formatEuro(receipt.amountCents) + ', ' + formatDate(receipt.receiptDate) + '. '
        + (receipt.memberId ? 'Liikme saldo ja tema nõuete jäägid muutuvad kohe. ' : '')
        + 'Kustutamine jääb logisse, aga laekumist tagasi võtta ei saa.'
    }
  },
  watch: {
    filters: {
      deep: true,
      handler() {
        this.editingId = null
        this.load(0)
      }
    },
    searchText() {
      clearTimeout(this.searchTimerId)
      this.searchTimerId = setTimeout(() => {
        if (this.searchText.trim() !== this.filters.search) {
          this.filters.search = this.searchText.trim()
        }
      }, SEARCH_DELAY_MS)
    }
  },
  methods: {
    load(page) {
      return this.show(AdminReceiptService.getReceipts(receiptParams(this.filters), page).then(response => [response.data]), page > 0)
    },
    // After a change: the member's other receipts may have changed too, so every page already shown is read again
    reload() {
      const pages = Array.from({ length: this.page + 1 }, (_, page) => page)
      return this.show(Promise.all(pages.map(page => AdminReceiptService.getReceipts(receiptParams(this.filters), page)))
        .then(responses => responses.map(response => response.data)), false)
    },
    show(request, isAdded) {
      const requestNumber = ++this.requestNumber
      this.isLoading = true
      return request
        .then(pages => {
          if (requestNumber !== this.requestNumber) {
            return
          }
          const rows = [...(isAdded ? this.receipts : []), ...pages.flatMap(page => page.receipts)]
          // A receipt added meanwhile moves rows to the next page: the same one is shown once
          this.receipts = [...new Map(rows.map(receipt => [receipt.receiptId, receipt])).values()]
          this.page = pages[pages.length - 1].page
          this.hasNext = pages[pages.length - 1].hasNext
          this.loadError = ''
        })
        .catch(error => {
          if (requestNumber === this.requestNumber) {
            this.loadError = getErrorMessageFor(error)
          }
        })
        .finally(() => {
          if (requestNumber === this.requestNumber) {
            this.isLoading = false
          }
        })
    },
    changeSort(column) {
      this.filters = { ...this.filters, ...nextSort(this.filters, column) }
    },
    clearFilters() {
      this.searchText = ''
      this.filters = { ...this.filters, ...NO_FILTERS }
    },
    openAddForm() {
      this.isAddOpen = true
      this.addMemberId = null
      this.entered = { count: 0, totalCents: 0 }
      this.duplicates = []
      this.addError = ''
      this.clearMessages()
    },
    openEditForm(receipt) {
      this.editingId = receipt.receiptId
      this.editError = ''
      this.clearMessages()
    },
    askToDelete(receipt) {
      this.receiptToDelete = receipt
      this.clearMessages()
    },
    addReceipt(request, isConfirmed) {
      this.isSaving = true
      this.addError = ''
      this.clearMessages()
      const check = isConfirmed ? Promise.resolve([]) : this.loadDuplicates(request)
      check
        .then(duplicates => {
          this.duplicates = duplicates
          return duplicates.length > 0 ? null : this.saveNew(request)
        })
        .catch(error => this.addError = getErrorMessageFor(error))
        .finally(() => this.isSaving = false)
    },
    // The payer's receipts around the day, whatever the list is filtered by
    loadDuplicates(request) {
      const payer = { payer: request.memberId === null ? UNKNOWN_PAYER : request.memberId }
      return Promise.all(monthsToCheck(request.receiptDate).map(month => this.loadAllPages(receiptParams({ ...payer, month: month }), 0)))
        .then(months => findDuplicates(months.flat(), request))
    },
    loadAllPages(params, page) {
      return AdminReceiptService.getReceipts(params, page).then(response => response.data.hasNext
        ? this.loadAllPages(params, page + 1).then(rest => [...response.data.receipts, ...rest])
        : response.data.receipts)
    },
    saveNew(request) {
      return AdminReceiptService.addReceipt(request)
        .then(() => {
          this.entered = { count: this.entered.count + 1, totalCents: this.entered.totalCents + request.amountCents }
          this.successMessage = 'Laekumine lisatud: ' + formatEuro(request.amountCents) + '.'
          if (this.$refs.addForm) {
            this.$refs.addForm.startNext()
          }
          return this.reload()
        })
        .catch(error => {
          this.addError = getErrorMessageFor(error)
          // No answer: it may have been added all the same
          if (!error.response) {
            this.addError += ' Vaata enne uuesti lisamist nimekirjast, kas laekumine jõudis kohale.'
            this.reload()
          }
        })
    },
    updateReceipt(receipt, request) {
      this.isSaving = true
      this.editError = ''
      this.clearMessages()
      AdminReceiptService.updateReceipt(receipt.receiptId, request)
        .then(response => {
          this.editingId = null
          this.successMessage = response.data.cityId === getAdminCityId() ? 'Laekumine salvestatud.'
            : 'Laekumine viidi linna ' + response.data.cityName + ' ja seda siin nimekirjas enam pole.'
          return this.reload()
        })
        .catch(error => this.handleChangeError(error, message => this.editError = message))
        .finally(() => this.isSaving = false)
    },
    deleteReceipt() {
      const receipt = this.receiptToDelete
      this.isSaving = true
      AdminReceiptService.deleteReceipt(receipt.receiptId, receipt.version)
        .then(() => {
          this.successMessage = 'Laekumine kustutatud: ' + payerName(receipt) + ', ' + formatEuro(receipt.amountCents) + '.'
          if (this.editingId === receipt.receiptId) {
            this.editingId = null
          }
          return this.reload()
        })
        .catch(error => this.handleChangeError(error, message => this.pageError = message))
        .finally(() => {
          this.isSaving = false
          this.receiptToDelete = null
        })
    },
    // Someone else saved first: the form starts again from what is saved now
    handleChangeError(error, showMessage) {
      if (error.response && error.response.status === HTTP_CONFLICT) {
        this.editingId = null
        this.pageError = 'Keegi muutis seda laekumist vahepeal, sinu muudatust ei salvestatud. Nimekiri on uuesti laaditud.'
        this.reload()
        return
      }
      showMessage(getErrorMessageFor(error))
    },
    clearMessages() {
      this.successMessage = ''
      this.pageError = ''
    },
    loadSources() {
      AdminReceiptService.getSources()
        .then(response => this.sources = response.data)
        .catch(error => this.pageError = 'Allikate nimekirja ei saanud laadida. ' + getErrorMessageFor(error))
    },
    // The list works without these: only the names to choose from are missing then
    loadChoices() {
      AdminMemberService.getMembers()
        .then(response => this.members = response.data)
        .catch(error => this.pageError = 'Liikmete nimekirja ei saanud laadida. ' + getErrorMessageFor(error))
      AdminCityService.getCities()
        .then(response => this.cities = response.data)
        .catch(() => this.cities = [])
    },
    nameOf(member) {
      return pickerName(member)
    }
  },
  beforeMount() {
    this.loadChoices()
    this.loadSources()
    this.load(0)
  },
  beforeUnmount() {
    clearTimeout(this.searchTimerId)
  }
}
</script>

<style scoped>
.btn-header {
  min-height: var(--touch-min);
  font-size: 17px;
}

.panel-title {
  font-size: 18px;
}

.add-header {
  margin-bottom: 14px;
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: baseline;
  gap: 4px 16px;
}

.entered {
  font-weight: 600;
}

.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
}

.filters .field {
  flex: 1 1 150px;
}

.filters .field--search {
  flex: 2 1 200px;
}

.filters .input-compact {
  width: 100%;
}

.hint {
  font-size: 14px;
}

.is-loading {
  opacity: 0.6;
}

.more {
  align-self: flex-start;
}

@media (max-width: 767px) {
  .filters .field {
    flex: 1 1 130px;
  }
}
</style>
