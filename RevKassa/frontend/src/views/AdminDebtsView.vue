<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Võlad{{ cityLabel }}</h1>
    </div>

    <p v-if="isLoading && !overview" class="text-muted" role="status">Laen võlgu…</p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <template v-if="overview">
      <FigureTiles :figures="figures" />
      <p v-if="overview.formerDebtorCount > 0" class="text-muted">{{ formerText }}</p>

      <ul class="ibans" aria-label="Kontod">
        <li v-for="account in overview.ibans" :key="account.cityId" class="iban">
          <span class="text-muted">{{ account.cityName }}</span>
          <template v-if="account.iban">
            <span class="iban-number">{{ formatIban(account.iban) }}</span>
            <button type="button" class="btn btn-secondary" :aria-label="'Kopeeri IBAN, ' + account.cityName"
                    @click="copyIban(account)">{{ copiedCityId === account.cityId ? 'Kopeeritud' : 'Kopeeri' }}</button>
          </template>
          <span v-else>IBAN on määramata</span>
        </li>
      </ul>

      <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
      <p v-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>

      <p v-if="overview.members.length === 0" class="card text-muted">Siin linnas pole kedagi, kellel oleks võlg või ettemaks.</p>
      <div v-else class="columns" :class="{ 'columns--two': isWide }">
        <DebtsList :debts="overview.members" :selected-id="selectedId" :is-detail-inside="!isWide" @event-select="toggleMember">
          <template #detail>
            <p v-if="detailError" class="form-error" role="alert">{{ detailError }}</p>
            <p v-else-if="!detail" class="text-muted" role="status">Laen…</p>
            <DebtDetail v-else :detail="detail" :is-editing="isEditing" :is-saving="isSaving" :save-error="saveError" @event-edit="openCommentForm"
                        @event-save="saveComment" @event-cancel="isEditing = false" />
          </template>
        </DebtsList>
        <section v-if="isWide" class="card side" aria-label="Valitud liige">
          <p v-if="selectedId === null" class="text-muted">Vali nimekirjast liige, et näha tema lahtisi nõudeid.</p>
          <p v-else-if="detailError" class="form-error" role="alert">{{ detailError }}</p>
          <p v-else-if="!detail" class="text-muted" role="status">Laen…</p>
          <DebtDetail v-else :detail="detail" :is-editing="isEditing" :is-saving="isSaving" :save-error="saveError" @event-edit="openCommentForm"
                      @event-save="saveComment" @event-cancel="isEditing = false" />
        </section>
      </div>
    </template>
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminDebtService from '@/api-services/AdminDebtService'
import DebtDetail from '@/components/common/DebtDetail.vue'
import FigureTiles from '@/components/common/FigureTiles.vue'
import DebtsList from '@/components/tables/DebtsList.vue'
import { adminCityLabel } from '@/utils/adminCity'
import { copyText } from '@/utils/clipboard'
import { debtName, memberIdFromQuery } from '@/utils/debts'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro, formatIban, plural } from '@/utils/format'

const HTTP_NOT_FOUND = 404
const HTTP_CONFLICT = 409
// The list and the details fit side by side, next to the admin menu
const WIDE = '(min-width: 1200px)'
const COPIED_SHOWN_MS = 2000

export default {
  name: 'AdminDebtsView',
  components: { DebtDetail, DebtsList, FigureTiles },
  data() {
    return {
      wideQuery: window.matchMedia(WIDE),
      isWide: window.matchMedia(WIDE).matches,
      cities: [],
      overview: null,
      isLoading: false,
      loadError: '',
      // Kept in the address, so "back" from the member's claims or receipts opens the same member
      selectedId: memberIdFromQuery(this.$route.query.member),
      detail: null,
      detailError: '',
      // Only the answer for the member chosen last is shown
      detailRequestNumber: 0,
      isEditing: false,
      isSaving: false,
      saveError: '',
      successMessage: '',
      pageError: '',
      copiedCityId: null,
      copiedTimerId: null
    }
  },
  computed: {
    cityLabel() {
      return adminCityLabel(this.cities)
    },
    figures() {
      const overview = this.overview
      return [
        { label: 'Liikmeid kokku', value: overview.memberCount },
        { label: 'Võlglasi', value: overview.debtorCount },
        { label: 'Lahtisi nõudeid', value: overview.openClaimCount },
        { label: 'Koguvõlg', value: formatEuro(overview.debtCents), isDebt: overview.debtCents > 0 },
        { label: 'Üle tähtaja', value: formatEuro(overview.overdueCents), isDebt: overview.overdueCents > 0 }
      ]
    },
    formerText() {
      return 'Lisaks on võlgu ' + plural(this.overview.formerDebtorCount, 'väljaarvatud või surnud liige', 'väljaarvatud või surnud liiget')
        + ', kokku ' + formatEuro(this.overview.formerDebtCents) + '. Neid nimekirjas ega arvudes pole.'
    }
  },
  watch: {
    isEditing() {
      this.updateIsWide()
    }
  },
  methods: {
    loadOverview() {
      this.isLoading = true
      return AdminDebtService.getDebts()
        .then(response => {
          this.overview = response.data
          this.loadError = ''
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    // A second click closes the member
    toggleMember(memberId) {
      this.clearMessages()
      this.select(memberId === this.selectedId ? null : memberId)
    },
    select(memberId) {
      this.selectedId = memberId
      this.detail = null
      this.isEditing = false
      this.$router.replace({ query: memberId === null ? {} : { member: memberId } })
      this.loadDetail()
    },
    loadDetail() {
      const requestNumber = ++this.detailRequestNumber
      this.detailError = ''
      if (this.selectedId === null) {
        return Promise.resolve()
      }
      return AdminDebtService.getMemberDebt(this.selectedId)
        .then(response => {
          if (requestNumber === this.detailRequestNumber) {
            this.detail = response.data
          }
        })
        .catch(error => {
          if (requestNumber === this.detailRequestNumber) {
            this.handleDetailError(error)
          }
        })
    },
    // The address may name a member of another city, chosen before the city was changed
    handleDetailError(error) {
      if (error.response && error.response.status === HTTP_NOT_FOUND) {
        this.select(null)
        return
      }
      this.detailError = getErrorMessageFor(error)
    },
    openCommentForm() {
      this.saveError = ''
      this.clearMessages()
      this.isEditing = true
    },
    saveComment(request) {
      const memberId = this.selectedId
      this.isSaving = true
      this.saveError = ''
      AdminDebtService.updateComment(memberId, request)
        .then(response => this.showSaved(response.data))
        .catch(error => this.handleSaveError(error, memberId))
        .finally(() => this.isSaving = false)
    },
    showSaved(debt) {
      this.overview.members = this.overview.members.map(member => member.memberId === debt.memberId ? debt : member)
      this.successMessage = 'Salvestatud: ' + debtName(debt) + '.'
      // Another member may have been chosen while this one was being saved
      if (this.selectedId === debt.memberId) {
        this.detail = { ...this.detail, member: debt }
        this.isEditing = false
      }
    },
    // Someone else saved first: what is saved now is shown instead
    handleSaveError(error, memberId) {
      if (error.response && error.response.status === HTTP_CONFLICT) {
        this.pageError = 'Keegi muutis seda liiget vahepeal, sinu muudatust ei salvestatud. Andmed on uuesti laaditud.'
        this.isEditing = false
        this.loadOverview()
        this.loadDetail()
        return
      }
      if (this.selectedId === memberId) {
        this.saveError = getErrorMessageFor(error)
        return
      }
      this.pageError = getErrorMessageFor(error)
    },
    clearMessages() {
      this.successMessage = ''
      this.pageError = ''
    },
    copyIban(account) {
      copyText(account.iban).then(copied => {
        if (!copied) {
          return
        }
        clearTimeout(this.copiedTimerId)
        this.copiedCityId = account.cityId
        this.copiedTimerId = setTimeout(() => this.copiedCityId = null, COPIED_SHOWN_MS)
      })
    },
    // Another layout builds the open form again and would lose what is typed (a tablet turned sideways): it waits
    updateIsWide() {
      if (!this.isEditing) {
        this.isWide = this.wideQuery.matches
      }
    },
    // The page works without the names: only the city after the heading is missing then
    loadCities() {
      AdminCityService.getCities()
        .then(response => this.cities = response.data)
        .catch(() => this.cities = [])
    },
    formatIban(iban) {
      return formatIban(iban)
    }
  },
  beforeMount() {
    this.wideQuery.addEventListener('change', this.updateIsWide)
    this.loadCities()
    this.loadOverview()
    this.loadDetail()
  },
  beforeUnmount() {
    this.wideQuery.removeEventListener('change', this.updateIsWide)
    clearTimeout(this.copiedTimerId)
  }
}
</script>

<style scoped>
.ibans {
  margin: 0;
  padding: 0;
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
  list-style: none;
}

.iban {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 12px;
}

.iban-number {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.columns {
  min-width: 0;
}

.columns--two {
  display: grid;
  grid-template-columns: minmax(0, 3fr) minmax(0, 2fr);
  align-items: start;
  gap: 16px;
}

/* A long list scrolls while the chosen member stays in sight */
.side {
  position: sticky;
  top: 16px;
  max-height: calc(100dvh - 32px);
  overflow-y: auto;
}
</style>
