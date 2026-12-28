<template>
  <main class="admin-page logs-page">
    <h1>Logid</h1>
    <p class="text-muted">
      Kes, millal ja mida tegi: muudatused, maksed, ostud, sisse- ja väljalogimised. Logi algas selle funktsiooni
      paigaldamisega.
    </p>

    <form class="filters card" role="search" aria-label="Logi filtrid" @submit.prevent>
      <label class="field">
        Alates
        <input v-model="filters.from" type="date" class="input-compact" :aria-invalid="isRangeInvalid">
      </label>
      <label class="field">
        Kuni
        <input v-model="filters.to" type="date" class="input-compact" :aria-invalid="isRangeInvalid">
      </label>
      <label v-if="cities.length > 1" class="field">
        Linn
        <select v-model="filters.cityId" class="input-compact">
          <option v-if="seesAllCities" value="">Kõik</option>
          <option v-for="city in cities" :key="city.cityId" :value="city.cityId">{{ city.name }}</option>
        </select>
      </label>
      <label class="field">
        Kes
        <select v-model="filters.actorId" class="input-compact">
          <option value="">Kõik</option>
          <option v-for="member in members" :key="member.memberId" :value="member.memberId">{{ member.displayName }}</option>
        </select>
      </label>
      <label class="field">
        Kategooria
        <select v-model="filters.category" class="input-compact">
          <option value="">Kõik</option>
          <option v-for="(label, category) in categories" :key="category" :value="category">{{ label }}</option>
        </select>
      </label>
      <label class="field field--search">
        Otsing
        <input v-model="searchText" type="search" class="input-compact" maxlength="100" placeholder="nimi, toode, IBAN…">
      </label>
    </form>

    <p v-if="isRangeInvalid" class="form-error" role="alert">Alguskuupäev ei tohi olla lõpukuupäevast hilisem.</p>
    <p v-else-if="errorMessage" class="alert-danger" role="alert">{{ errorMessage }}</p>
    <p v-if="isLoading && entries.length === 0" class="text-muted" role="status">Laen logi…</p>
    <p v-else-if="!isLoading && !errorMessage && entries.length === 0" class="card text-muted">Selliseid ridu pole.</p>

    <div v-if="entries.length > 0" class="table-card" :class="{ 'is-loading': isLoading }">
      <table class="data-table">
        <thead>
          <tr>
            <th>Aeg</th>
            <th>Kes</th>
            <th>Mida tegi</th>
            <th>Millega</th>
            <th>Üksikasjad</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="entry in entries" :key="entry.logId" :class="{ 'row-failed': entry.action === 'LOGIN_FAILED' }">
            <td class="nowrap">{{ formatDate(entry.createdAt) }}</td>
            <td>
              <span :class="{ 'text-muted': !entry.actorName }">{{ actorLabel(entry) }}</span>
              <span v-if="entry.loginMethod" class="text-muted method"> · {{ loginMethodLabel(entry.loginMethod) }}</span>
            </td>
            <td>
              {{ actionLabel(entry.action) }}
              <span class="text-muted category">{{ categoryLabel(entry.category) }}</span>
            </td>
            <td>
              <AdminLink v-if="entry.targetType === 'MEMBER' && entry.targetId"
                           :to="{ name: 'admin-member', params: { id: entry.targetId } }">{{ entry.targetName }}</AdminLink>
              <AdminLink v-else-if="entry.targetType === 'PRODUCT' && entry.targetId"
                           :to="{ name: 'admin-product', params: { id: entry.targetId } }">{{ entry.targetName }}</AdminLink>
              <AdminLink v-else-if="entry.targetType === 'EVENT' && entry.targetId"
                           :to="{ name: 'admin-event', params: { id: entry.targetId } }">{{ entry.targetName }}</AdminLink>
              <template v-else>{{ entry.targetName }}</template>
            </td>
            <td class="details">{{ entry.details }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <button v-if="hasNext" type="button" class="btn btn-secondary older" :disabled="isLoading" @click="load(page + 1)">
      Näita vanemaid
    </button>
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminLogService from '@/api-services/AdminLogService'
import AdminMemberService from '@/api-services/AdminMemberService'
import AdminLink from '@/components/common/AdminLink.vue'
import { getAdminCityId, seesAllCities } from '@/utils/adminCity'
import { canView } from '@/utils/adminRights'
import { actionLabel, actorLabel, CATEGORY_LABELS, categoryLabel, loginMethodLabel } from '@/utils/auditLog'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate } from '@/utils/format'
import { getSession } from '@/utils/session'

// Wait this long after the last key before searching, so typing a name sends one request, not one per letter
const SEARCH_DELAY_MS = 350

export default {
  name: 'AdminLogsView',
  components: { AdminLink },
  data() {
    const allCities = seesAllCities(getSession(), 'LOGS')
    return {
      seesAllCities: allCities,
      cities: [],
      // Logins and shared data have no city: they are only in the list of all cities
      filters: { from: '', to: '', cityId: allCities ? '' : getAdminCityId(), actorId: '', category: '', search: '' },
      searchText: '',
      searchTimerId: null,
      members: [],
      categories: CATEGORY_LABELS,
      entries: [],
      page: 0,
      hasNext: false,
      isLoading: false,
      errorMessage: '',
      // Only the answer to the latest request is shown: an older, slower one must not overwrite it
      requestNumber: 0
    }
  },
  computed: {
    isRangeInvalid() {
      return this.filters.from !== '' && this.filters.to !== '' && this.filters.from > this.filters.to
    }
  },
  watch: {
    filters: {
      deep: true,
      handler() {
        if (!this.isRangeInvalid) {
          this.load(0)
        }
      }
    },
    searchText() {
      clearTimeout(this.searchTimerId)
      this.searchTimerId = setTimeout(() => this.filters.search = this.searchText.trim(), SEARCH_DELAY_MS)
    }
  },
  methods: {
    load(page) {
      const requestNumber = ++this.requestNumber
      this.isLoading = true
      AdminLogService.getLogs(this.filters, page)
        .then(response => {
          if (requestNumber === this.requestNumber) {
            this.showPage(response.data)
          }
        })
        .catch(error => {
          if (requestNumber === this.requestNumber) {
            this.errorMessage = getErrorMessageFor(error)
          }
        })
        .finally(() => {
          if (requestNumber === this.requestNumber) {
            this.isLoading = false
          }
        })
    },
    // A later page is added below the rows already shown
    showPage(logPage) {
      this.entries = logPage.page === 0 ? logPage.entries : [...this.entries, ...logPage.entries]
      this.page = logPage.page
      this.hasNext = logPage.hasNext
      this.errorMessage = ''
    },
    // The filter still works without the list: only the "Kes" choice is missing then
    loadMembers() {
      AdminMemberService.getMembers()
        .then(response => this.members = response.data)
        .catch(() => this.members = [])
    },
    // Likewise only the "Linn" choice is missing without it
    loadCities() {
      AdminCityService.getCities()
        .then(response => this.cities = response.data.filter(city => canView('LOGS', city.cityId)))
        .catch(() => this.cities = [])
    },
    actionLabel(action) {
      return actionLabel(action)
    },
    actorLabel(entry) {
      return actorLabel(entry)
    },
    categoryLabel(category) {
      return categoryLabel(category)
    },
    loginMethodLabel(loginMethod) {
      return loginMethodLabel(loginMethod)
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    }
  },
  beforeMount() {
    this.loadMembers()
    this.loadCities()
    this.load(0)
  },
  beforeUnmount() {
    clearTimeout(this.searchTimerId)
  }
}
</script>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
}

.filters .field {
  flex: 0 1 170px;
}

.filters .field--search {
  flex: 1 1 220px;
}

.filters .input-compact {
  width: 100%;
}

.data-table {
  min-width: 860px;
}

.nowrap {
  white-space: nowrap;
}

.method,
.category {
  font-size: 13px;
}

.category {
  display: block;
}

.details {
  max-width: 420px;
  overflow-wrap: anywhere;
}

.row-failed td:first-child {
  box-shadow: inset 3px 0 0 var(--color-debt);
}

.is-loading {
  opacity: 0.6;
}

.older {
  align-self: flex-start;
}
</style>
