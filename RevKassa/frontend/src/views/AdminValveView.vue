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
      <h2 id="reports-title">Varasemad valved</h2>
      <ValveLog is-admin />
    </section>
  </main>
</template>

<script>
import AdminValveService from '@/api-services/AdminValveService'
import ValveLog from '@/components/tables/ValveLog.vue'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessageFor } from '@/utils/errorMessages'

export default {
  name: 'AdminValveView',
  components: { ValveLog },
  data() {
    return {
      canEdit: canEdit('VALVE'),
      levels: [],
      selectedLevelIds: [],
      isLoadingLevels: false,
      isSavingLevels: false,
      levelsError: '',
      levelsMessage: ''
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
    }
  },
  beforeMount() {
    this.loadLevels()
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
</style>
