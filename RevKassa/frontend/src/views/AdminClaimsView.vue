<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Nõuded{{ cityLabel }}</h1>
      <button v-if="canEdit && !isAddOpen" type="button" class="btn btn-primary btn-header" @click="openAddForm">Lisa nõue</button>
    </div>

    <section v-if="isAddOpen" class="panel" aria-labelledby="add-title">
      <h2 id="add-title" class="panel-title">Lisa nõue{{ cityLabel }}</h2>
      <ClaimForm ref="addForm" :members="members" :is-saving="isSaving" :error-message="addError" @event-save="addClaims" @event-cancel="isAddOpen = false" />
    </section>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>

    <div class="views" role="group" aria-label="Vaade">
      <button v-for="option in views" :key="option.value" type="button" class="btn btn-secondary view-button"
              :class="{ 'view-button--on': filters.view === option.value }" :aria-pressed="filters.view === option.value"
              @click="changeView(option.value)">{{ option.label }}</button>
    </div>

    <form class="filters card" role="search" aria-label="Nõuete filtrid" @submit.prevent>
      <label class="field">
        Liige
        <select v-model="filters.memberId" class="input-compact">
          <option value="">Kõik</option>
          <option v-for="member in sortedMembers" :key="member.memberId" :value="member.memberId">{{ nameOf(member) }}</option>
        </select>
      </label>
      <label class="field">
        Kuu
        <input v-model="filters.month" class="input-compact" type="month" placeholder="aaaa-kk">
      </label>
      <label v-if="statuses.length > 0" class="field">
        Staatus
        <select v-model="filters.status" class="input-compact">
          <option value="">Kõik</option>
          <option v-for="status in statuses" :key="status" :value="status">{{ statusLabel(status) }}</option>
        </select>
      </label>
      <label class="field">
        Allikas
        <input v-model="sourceText" class="input-compact" type="search" maxlength="100" list="claim-sources" placeholder="täpne nimi">
        <datalist id="claim-sources"><option v-for="source in shownSources" :key="source" :value="source"></option></datalist>
      </label>
      <label class="field field--search">
        Otsing
        <input v-model="searchText" class="input-compact" type="search" maxlength="100" placeholder="nimi, mis, kommentaar…">
      </label>
      <button v-if="hasFilters" type="button" class="btn btn-secondary" @click="clearFilters">Tühjenda</button>
    </form>

    <p class="text-muted hint">
      Baari ostud on jäägis arvestatud, aga siin nimekirjas neid pole.
      <template v-if="filters.view === 'OPEN'">Välja arvatud liikmete nõudeid siin ei ole.</template>
    </p>

    <p v-if="isLoading && claims.length === 0" class="text-muted" role="status">Laen nõudeid…</p>
    <p v-else-if="!isLoading && !loadError && claims.length === 0" class="card text-muted">Selliseid nõudeid pole.</p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <ClaimsList v-if="claims.length > 0" :class="{ 'is-loading': isLoading }" :claims="claims" :view="filters.view" :sort="filters.sort"
                :descending="filters.descending" :can-edit="canEdit" :editing-id="editingId" @event-sort="changeSort" @event-edit="openEditForm"
                @event-delete="askToDelete">
      <template #edit="{ claim }">
        <ClaimForm :key="claim.claimId + '-' + claim.version" :claim="claim" :members="members" :cities="editableCities" :is-saving="isSaving"
                   :error-message="editError" @event-save="updateClaim(claim, $event)" @event-cancel="editingId = null" />
      </template>
    </ClaimsList>
    <button v-if="hasNext" type="button" class="btn btn-secondary more" :disabled="isLoading" @click="load(page + 1)">Laadi veel</button>

    <ConfirmModal v-if="claimToDelete" title="Kustutada nõue?" :text="deleteText" confirm-label="Kustuta nõue" is-danger :is-busy="isSaving"
                  @event-confirm="deleteClaim" @event-cancel="claimToDelete = null" />
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminClaimService from '@/api-services/AdminClaimService'
import AdminMemberService from '@/api-services/AdminMemberService'
import ClaimForm from '@/components/forms/ClaimForm.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import ClaimsList from '@/components/tables/ClaimsList.vue'
import { adminCityLabel, getAdminCityId } from '@/utils/adminCity'
import { canEdit } from '@/utils/adminRights'
import { CLAIM_STATUSES, CLAIM_VIEWS, claimParams, nextSort, statusesOf } from '@/utils/claims'
import { memberIdFromQuery } from '@/utils/debts'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro, plural } from '@/utils/format'
import { byPickerName, pickerName } from '@/utils/memberPicker'

const HTTP_CONFLICT = 409
// Wait this long after the last key before searching
const SEARCH_DELAY_MS = 350
const NO_FILTERS = { memberId: '', month: '', status: '', source: '', search: '' }

export default {
  name: 'AdminClaimsView',
  components: { ClaimForm, ClaimsList, ConfirmModal },
  data() {
    // The page "Liikmemaks" links to the claims it added by their source, "Repart" by their text, "Võlad" to one member's claims
    const source = String(this.$route.query.source || '')
    const search = String(this.$route.query.search || '')
    return {
      canEdit: canEdit('CLAIMS'),
      views: CLAIM_VIEWS,
      filters: { ...NO_FILTERS, view: 'ALL', memberId: memberIdFromQuery(this.$route.query.member) || '', source: source, search: search, sort: '', descending: false },
      sourceText: source,
      searchText: search,
      searchTimerId: null,
      members: [],
      cities: [],
      claims: [],
      page: 0,
      hasNext: false,
      isLoading: false,
      loadError: '',
      // Only the answer to the latest request is shown
      requestNumber: 0,
      successMessage: '',
      pageError: '',
      isAddOpen: false,
      addError: '',
      editingId: null,
      editError: '',
      claimToDelete: null,
      isSaving: false
    }
  },
  computed: {
    cityLabel() {
      return adminCityLabel(this.cities)
    },
    statuses() {
      return statusesOf(this.filters.view)
    },
    sortedMembers() {
      return [...this.members].sort(byPickerName)
    },
    // Suggestions for the source filter: those on the rows already shown
    shownSources() {
      return [...new Set(this.claims.map(claim => claim.source).filter(Boolean))].sort()
    },
    hasFilters() {
      return this.sourceText !== '' || this.searchText !== '' || Object.keys(NO_FILTERS).some(name => this.filters[name] !== '')
    },
    // Moving a claim needs the right to edit in the other city too
    editableCities() {
      return this.cities.filter(city => canEdit('CLAIMS', city.cityId))
    },
    deleteText() {
      const claim = this.claimToDelete
      return (claim.registerName || claim.memberName) + ', ' + claim.description + ', ' + formatEuro(claim.amountCents)
        + '. Liikme saldo ja tema teiste nõuete jäägid muutuvad kohe. Kustutamine jääb logisse, aga nõuet tagasi võtta ei saa.'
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
      this.applyTextsLater()
    },
    sourceText() {
      this.applyTextsLater()
    }
  },
  methods: {
    load(page) {
      return this.show(AdminClaimService.getClaims(claimParams(this.filters), page).then(response => [response.data]), page > 0)
    },
    // After a change: the other claims of the member may have changed too, so every page already shown is read again
    reload() {
      const pages = Array.from({ length: this.page + 1 }, (_, page) => page)
      return this.show(Promise.all(pages.map(page => AdminClaimService.getClaims(claimParams(this.filters), page)))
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
          const rows = [...(isAdded ? this.claims : []), ...pages.flatMap(page => page.claims)]
          // A claim added meanwhile moves rows to the next page: the same one is shown once
          this.claims = [...new Map(rows.map(claim => [claim.claimId, claim])).values()]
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
    changeView(view) {
      const status = statusesOf(view).includes(this.filters.status) ? this.filters.status : ''
      this.filters = { ...this.filters, view: view, status: status, sort: '', descending: false }
    },
    changeSort(column) {
      this.filters = { ...this.filters, ...nextSort(this.filters, column) }
    },
    applyTextsLater() {
      clearTimeout(this.searchTimerId)
      this.searchTimerId = setTimeout(() => {
        const source = this.sourceText.trim()
        const search = this.searchText.trim()
        if (source !== this.filters.source || search !== this.filters.search) {
          this.filters = { ...this.filters, source: source, search: search }
        }
      }, SEARCH_DELAY_MS)
    },
    clearFilters() {
      this.sourceText = ''
      this.searchText = ''
      this.filters = { ...this.filters, ...NO_FILTERS }
    },
    openAddForm() {
      this.isAddOpen = true
      this.addError = ''
      this.clearMessages()
    },
    openEditForm(claim) {
      this.editingId = claim.claimId
      this.editError = ''
      this.clearMessages()
    },
    askToDelete(claim) {
      this.claimToDelete = claim
      this.clearMessages()
    },
    addClaims(claims) {
      this.isSaving = true
      this.addError = ''
      this.clearMessages()
      AdminClaimService.addClaims(claims)
        .then(() => {
          const totalCents = claims.reduce((total, claim) => total + claim.amountCents, 0)
          this.successMessage = 'Lisatud ' + plural(claims.length, 'nõue', 'nõuet') + ', kokku ' + formatEuro(totalCents) + '.'
          if (this.$refs.addForm) {
            this.$refs.addForm.startNext()
          }
          return this.reload()
        })
        .catch(error => {
          this.addError = getErrorMessageFor(error)
          // No answer: they may have been added all the same
          if (!error.response) {
            this.addError += ' Vaata enne uuesti lisamist nimekirjast, kas nõuded jõudsid kohale.'
            this.reload()
          }
        })
        .finally(() => this.isSaving = false)
    },
    updateClaim(claim, request) {
      this.isSaving = true
      this.editError = ''
      this.clearMessages()
      AdminClaimService.updateClaim(claim.claimId, request)
        .then(response => {
          this.editingId = null
          this.successMessage = response.data.cityId === getAdminCityId() ? 'Nõue salvestatud.'
            : 'Nõue viidi linna ' + response.data.cityName + ' ja seda siin nimekirjas enam pole.'
          return this.reload()
        })
        .catch(error => this.handleChangeError(error, message => this.editError = message))
        .finally(() => this.isSaving = false)
    },
    deleteClaim() {
      const claim = this.claimToDelete
      this.isSaving = true
      AdminClaimService.deleteClaim(claim.claimId, claim.version)
        .then(() => {
          this.successMessage = 'Nõue kustutatud: ' + (claim.registerName || claim.memberName) + ', ' + formatEuro(claim.amountCents) + '.'
          if (this.editingId === claim.claimId) {
            this.editingId = null
          }
          return this.reload()
        })
        .catch(error => this.handleChangeError(error, message => this.pageError = message))
        .finally(() => {
          this.isSaving = false
          this.claimToDelete = null
        })
    },
    // Someone else saved first: the form starts again from what is saved now
    handleChangeError(error, showMessage) {
      if (error.response && error.response.status === HTTP_CONFLICT) {
        this.editingId = null
        this.pageError = 'Keegi muutis seda nõuet vahepeal, sinu muudatust ei salvestatud. Nimekiri on uuesti laaditud.'
        this.reload()
        return
      }
      showMessage(getErrorMessageFor(error))
    },
    clearMessages() {
      this.successMessage = ''
      this.pageError = ''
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
    statusLabel(status) {
      return CLAIM_STATUSES[status].label
    },
    nameOf(member) {
      return pickerName(member)
    }
  },
  beforeMount() {
    this.loadChoices()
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
  margin-bottom: 14px;
  font-size: 18px;
}

.views {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.view-button--on {
  border-color: var(--color-accent);
  background: var(--color-surface-raised);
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

  .view-button {
    flex: 1 1 0;
    padding: 0 8px;
  }
}
</style>
