<template>
  <main class="admin-page valve-admin-page">
    <h1>Valve</h1>
    <p class="text-muted">
      Valves olev liige loeb üle õlled ja kassa ning jätab märkused järgmisele. Menüüs on "Valve" allpool
      märgitud tasemete liikmetel; adminid näevad seda alati.
    </p>

    <section class="card levels-card" aria-labelledby="levels-title">
      <h2 id="levels-title">Kes saavad valvet pidada</h2>
      <p v-if="levelsError" class="alert-danger" role="alert">{{ levelsError }}</p>
      <p v-if="isLoadingLevels" class="text-muted" role="status">Laen tasemeid…</p>
      <form v-else-if="levels.length > 0" class="levels-form" novalidate @submit.prevent="saveLevels">
        <fieldset class="levels" aria-label="Liikmetasemed">
          <label v-for="level in levels" :key="level.levelId" class="level-option">
            <input v-model="selectedLevelIds" type="checkbox" :value="level.levelId" :disabled="!canEdit">
            <span>{{ level.name }}<span v-if="!level.active" class="text-muted"> (kasutusest maas)</span></span>
          </label>
        </fieldset>
        <div class="levels-footer">
          <span v-if="selectedLevelIds.length === 0" class="text-muted">Valvet saavad pidada ainult adminid.</span>
          <button v-if="canEdit" type="submit" class="btn btn-primary" :disabled="isSavingLevels || !hasChanges">Salvesta</button>
        </div>
        <p v-if="levelsMessage" class="form-success" role="status">{{ levelsMessage }}</p>
      </form>
    </section>

    <section class="list-section" aria-labelledby="reports-title">
      <h2 id="reports-title">Valve kanded</h2>
      <p v-if="reportsError" class="alert-danger" role="alert">{{ reportsError }}</p>
      <p v-if="isLoadingReports && reports.length === 0" class="text-muted" role="status">Laen…</p>
      <p v-else-if="!reportsError && reports.length === 0" class="card text-muted">Valve kandeid veel pole.</p>
      <div v-else class="table-card">
        <table class="data-table">
          <thead>
            <tr>
              <th>Aeg</th>
              <th>Kes</th>
              <th>Märkused</th>
              <th class="num">Õlled</th>
              <th class="num">Kassa</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="report in reports" :key="report.reportId">
              <td class="nowrap">{{ formatDate(report.createdAt) }}</td>
              <td>{{ report.memberName }}</td>
              <td class="note">{{ report.note || '—' }}</td>
              <td class="num">{{ report.productsCounted === null ? '—' : report.productsCounted + ' toodet' }}</td>
              <td class="num nowrap" :class="cashClass(report)">{{ cashText(report) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <button v-if="hasNext" type="button" class="btn btn-secondary older" :disabled="isLoadingReports"
              @click="loadReports(page + 1)">Näita vanemaid</button>
    </section>
  </main>
</template>

<script>
import AdminValveService from '@/api-services/AdminValveService'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro } from '@/utils/format'

export default {
  name: 'AdminValveView',
  data() {
    return {
      canEdit: canEdit('VALVE'),
      levels: [],
      selectedLevelIds: [],
      isLoadingLevels: false,
      isSavingLevels: false,
      levelsError: '',
      levelsMessage: '',
      reports: [],
      page: 0,
      hasNext: false,
      isLoadingReports: false,
      reportsError: ''
    }
  },
  computed: {
    savedLevelIds() {
      return this.levels.filter(level => level.allowed).map(level => level.levelId)
    },
    hasChanges() {
      return [...this.selectedLevelIds].sort().join() !== [...this.savedLevelIds].sort().join()
    }
  },
  methods: {
    loadLevels() {
      this.isLoadingLevels = true
      AdminValveService.getLevels()
        .then(response => this.showLevels(response.data))
        .catch(error => this.levelsError = getErrorMessageFor(error))
        .finally(() => this.isLoadingLevels = false)
    },
    showLevels(levels) {
      this.levels = levels
      this.selectedLevelIds = this.savedLevelIds
      this.levelsError = ''
    },
    saveLevels() {
      this.isSavingLevels = true
      this.levelsMessage = ''
      AdminValveService.saveLevels(this.selectedLevelIds)
        .then(response => {
          this.showLevels(response.data)
          this.levelsMessage = 'Salvestatud. Liikmed näevad muudatust järgmisel sisselogimisel.'
        })
        .catch(error => this.levelsError = getErrorMessageFor(error))
        .finally(() => this.isSavingLevels = false)
    },
    loadReports(page) {
      this.isLoadingReports = true
      AdminValveService.getReports(page)
        .then(response => this.showReports(response.data))
        .catch(error => this.reportsError = getErrorMessageFor(error))
        .finally(() => this.isLoadingReports = false)
    },
    // A later page is added below the rows already shown
    showReports(reportPage) {
      this.reports = reportPage.page === 0 ? reportPage.reports : [...this.reports, ...reportPage.reports]
      this.page = reportPage.page
      this.hasNext = reportPage.hasNext
      this.reportsError = ''
    },
    cashText(report) {
      if (report.cashCountedCents === null) {
        return '—'
      }
      const difference = report.cashDifferenceCents
      return formatEuro(report.cashCountedCents) + (difference === 0 ? ' · klapib' : ' · ' + (difference > 0 ? '+' : '') + formatEuro(difference))
    },
    cashClass(report) {
      if (report.cashDifferenceCents === null || report.cashDifferenceCents === 0) {
        return ''
      }
      return report.cashDifferenceCents < 0 ? 'text-debt' : 'text-prepaid'
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    }
  },
  beforeMount() {
    this.loadLevels()
    this.loadReports(0)
  }
}
</script>

<style scoped>
.valve-admin-page {
  max-width: 1080px;
}

.valve-admin-page h2 {
  font-size: 19px;
}

.levels-card,
.levels-form,
.list-section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.levels {
  margin: 0;
  padding: 0;
  border: none;
  display: flex;
  flex-wrap: wrap;
  gap: 8px 18px;
}

.level-option {
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.level-option input {
  width: 20px;
  height: 20px;
}

.levels-footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
  gap: 14px;
}

.data-table {
  min-width: 720px;
}

.nowrap {
  white-space: nowrap;
}

.note {
  max-width: 420px;
  white-space: pre-line;
  overflow-wrap: anywhere;
}

.older {
  align-self: flex-start;
}
</style>
