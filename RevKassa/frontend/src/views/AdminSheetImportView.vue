<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Laekuri tabel</h1>
    </div>

    <p v-if="isLoading" class="text-muted" role="status">Laen…</p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <section v-if="done" class="card section" aria-labelledby="done-title">
      <h2 id="done-title">Laekuri tabel on imporditud</h2>
      <p role="status">
        {{ formatDate(done.importedAt, 'dateTime') }}, {{ done.importedBy }}. Rakendusse tuli {{ countsText(done.memberCount, done.claimCount, done.receiptCount) }}.
      </p>
      <p class="text-muted">Keegi ei saanud e-kirja ega PIN-koodi. Uue PIN-koodi ja kutse saab liikmele saata Liikmete lehel, kui ta hakkab rakendust kasutama.</p>
      <div class="buttons">
        <router-link :to="{ name: 'admin-debts' }" class="btn btn-secondary">Võlad</router-link>
        <router-link :to="{ name: 'admin-claims' }" class="btn btn-secondary">Nõuded</router-link>
        <router-link :to="{ name: 'admin-receipts' }" class="btn btn-secondary">Laekumised</router-link>
        <router-link :to="{ name: 'admin-members' }" class="btn btn-secondary">Liikmed</router-link>
      </div>
    </section>
    <SheetComparison v-if="done" :done="done" :cities="activeCities" @event-ended="done = $event" @event-reload="load" />

    <template v-if="isReady && !done">
      <section class="card section" aria-labelledby="file-title">
        <h2 id="file-title">1. Vali tabel</h2>
        <p class="text-muted">
          Laadi laekuri tabel Google Sheetsist alla Exceli failina (Fail → Laadi alla → Microsoft Excel) ja vali see siin.
          Kontrollimine ei salvesta midagi ja keegi ei saa e-kirja. Importida saab ühe korra.
        </p>
        <input ref="fileInput" class="visually-hidden" type="file" accept=".xlsx" aria-label="Vali laekuri tabel" tabindex="-1" @change="chooseFile">
        <div class="buttons">
          <button type="button" class="btn" :class="preview ? 'btn-secondary' : 'btn-primary'" :disabled="isChecking || isImporting"
                  @click="$refs.fileInput.click()">{{ preview ? 'Vali uus fail' : 'Vali fail' }}</button>
          <span v-if="isChecking" role="status">Kontrollin faili…</span>
          <span v-else-if="preview" class="file-name">{{ fileName }}</span>
        </div>
        <p v-if="fileError" class="form-error" role="alert">{{ fileError }}</p>
      </section>

      <template v-if="preview">
        <section class="section" aria-labelledby="check-title">
          <h2 id="check-title">2. Kontrolli</h2>
          <FigureTiles :figures="figures" />
        </section>

        <section class="section" aria-labelledby="differences-title">
          <h3 id="differences-title">Võrdlus tabeliga</h3>
          <p v-if="preview.unexpectedDifferenceCount === 0" class="form-success">Rakendus arvutab samad jäägid, staatused, saldod ja kuud nagu tabel.</p>
          <template v-else>
            <p class="alert-danger">
              {{ plural(preview.unexpectedDifferenceCount, 'tulemus erineb', 'tulemust erineb') }} tabelist. Selgita need enne importi välja:
              pärast importi kehtib rakenduse arvutus.
            </p>
            <SheetDifferencesTable :rows="unexpectedDifferences.map(differenceRow)" />
            <p v-if="unexpectedDifferences.length < preview.unexpectedDifferenceCount" class="text-muted">Näha on esimesed {{ unexpectedDifferences.length }}.</p>
          </template>
          <details v-if="expectedDifferences.length > 0">
            <summary>Tabeli enda teadaolevad vead ({{ expectedDifferences.length }})</summary>
            <p class="text-muted details-text">Nendes kohtades arvutab tabel ise valesti: ta jätab saldost välja viimase nõude ega arvesta nimeta laekumist.</p>
            <SheetDifferencesTable :rows="expectedDifferences.map(differenceRow)" />
          </details>
        </section>

        <section v-if="preview.problems.length > 0" class="section" aria-labelledby="problems-title">
          <h3 id="problems-title">Tähelepanekud tabeli kohta</h3>
          <SheetProblems :problems="preview.problems" />
        </section>

        <section v-if="duplicates.length > 0" class="section" aria-labelledby="duplicates-title">
          <h3 id="duplicates-title">Võib-olla juba rakenduses ({{ duplicates.length }})</h3>
          <p class="text-muted">
            Samal liikmel on rakenduses juba sama summa ja kuupäevaga rida. Pärast importi on see kaks korda, kuni üks neist kustutatakse
            Nõuete või Laekumiste lehel.
          </p>
          <ul class="card duplicates">
            <li v-for="duplicate in duplicates" :key="duplicate.claimId + '-' + duplicate.receiptId">{{ duplicateText(duplicate) }}</li>
          </ul>
        </section>

        <section class="section" aria-labelledby="members-title">
          <h3 id="members-title">Kes saab read ja millises linnas</h3>
          <p class="text-muted">
            Kõik ühe liikme nõuded ja laekumised lähevad ühte linna. Kui tabelis konventi pole, on linn oletatud – vaata need üle.
            Kontoga seotud liikmele jäävad tema nimi, kodulinn ja PIN.
          </p>
          <p v-if="uncheckedAccountCount > 0" class="alert-danger">
            Valisid konto ise ({{ uncheckedAccountCount }}). Nende kontode puhul pole kontrollitud, kas samad nõuded ja laekumised on rakenduses juba olemas.
            Vaata need enne importi ise üle.
          </p>
          <SheetMembersTable :key="preview.fileHash" :members="preview.members" :choices="choices" :cities="activeCities" :accounts="accounts"
                             :is-disabled="isImporting" @event-change="choices = $event" />
        </section>

        <section class="card section" aria-labelledby="import-title">
          <h2 id="import-title">3. Impordi</h2>
          <p>
            Rakendusse tuleb {{ previewCounts }}<template v-if="changedCount > 0"> (sinu muudetud: {{ plural(changedCount, 'liige', 'liiget') }})</template>.
            <strong>Keegi ei saa e-kirja ega PIN-koodi.</strong>
          </p>
          <p v-if="!preview.importable" class="form-error">Importida ei saa enne, kui punasega märgitud read on tabelis parandatud. Seejärel vali uus fail.</p>
          <p v-if="importError" class="alert-danger" role="alert">{{ importError }}</p>
          <div class="buttons">
            <button type="button" class="btn btn-primary" :disabled="!preview.importable || isImporting || isChecking" @click="isConfirmOpen = true">Impordi</button>
            <span v-if="isImporting" role="status">Impordin… ära sulge lehte.</span>
          </div>
        </section>
      </template>
    </template>

    <ConfirmModal v-if="isConfirmOpen" title="Importida laekuri tabel?" :text="confirmText" confirm-label="Impordi" :is-danger="hasWarnings"
                  @event-confirm="importSheet" @event-cancel="isConfirmOpen = false" />
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminMemberService from '@/api-services/AdminMemberService'
import AdminSheetImportService from '@/api-services/AdminSheetImportService'
import FigureTiles from '@/components/common/FigureTiles.vue'
import SheetComparison from '@/components/common/SheetComparison.vue'
import SheetProblems from '@/components/common/SheetProblems.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import SheetDifferencesTable from '@/components/tables/SheetDifferencesTable.vue'
import SheetMembersTable from '@/components/tables/SheetMembersTable.vue'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, plural } from '@/utils/format'
import {
  chosenMemberId, countsText, differenceRow, duplicatesOnFoundAccounts, duplicateText, importRequest, isAccountChanged, keepChoices,
  MAX_FILE_BYTES
} from '@/utils/sheetImport'

const ERROR_ALREADY_IMPORTED = 178

export default {
  name: 'AdminSheetImportView',
  components: { ConfirmModal, FigureTiles, SheetComparison, SheetDifferencesTable, SheetMembersTable, SheetProblems },
  data() {
    return {
      isLoading: false,
      isReady: false,
      loadError: '',
      // The finished import; null while it is not done
      done: null,
      cities: [],
      accounts: [],
      // A copy in memory: the file on the disk may be saved again after it was checked
      file: null,
      fileName: '',
      fileError: '',
      isChecking: false,
      preview: null,
      choices: {},
      isConfirmOpen: false,
      isImporting: false,
      importError: ''
    }
  },
  computed: {
    activeCities() {
      return this.cities.filter(city => city.active)
    },
    figures() {
      return [
        { label: 'Liikmeid', value: this.preview.members.length },
        { label: 'Nõudeid', value: this.preview.claimCount },
        { label: 'Laekumisi', value: this.preview.receiptCount },
        { label: 'Ootamatuid erinevusi', value: this.preview.unexpectedDifferenceCount, isDebt: this.preview.unexpectedDifferenceCount > 0 }
      ]
    },
    unexpectedDifferences() {
      return this.preview.differences.filter(difference => !difference.expected)
    },
    expectedDifferences() {
      return this.preview.differences.filter(difference => difference.expected)
    },
    duplicates() {
      return duplicatesOnFoundAccounts(this.preview, this.choices)
    },
    uncheckedAccountCount() {
      return this.preview.members.filter(member => isAccountChanged(member, this.choices) && chosenMemberId(member, this.choices) !== null).length
    },
    changedCount() {
      return Object.keys(this.choices).length
    },
    previewCounts() {
      return countsText(this.preview.members.length, this.preview.claimCount, this.preview.receiptCount)
    },
    hasWarnings() {
      return this.preview.unexpectedDifferenceCount > 0 || this.duplicates.length > 0 || this.uncheckedAccountCount > 0
    },
    confirmText() {
      const warnings = [
        this.preview.unexpectedDifferenceCount > 0 && 'Tabelist erinevaid tulemusi: ' + this.preview.unexpectedDifferenceCount + '.',
        this.duplicates.length > 0 && 'Võib-olla juba rakenduses olevaid ridu: ' + this.duplicates.length + '.',
        this.uncheckedAccountCount > 0 && 'Sinu valitud kontosid, mille ridu pole võrreldud: ' + this.uncheckedAccountCount + '.'
      ].filter(Boolean)
      return [...warnings, 'Rakendusse tuleb ' + this.previewCounts + '. Seda saab teha ainult ühe korra ja tagasi võtta ei saa. Keegi ei saa e-kirja.'].join(' ')
    }
  },
  methods: {
    // Choosing a city or an account needs the lists, so the page does not work without them
    load() {
      this.isLoading = true
      Promise.all([AdminSheetImportService.getImport(), AdminCityService.getCities(), AdminMemberService.getMembers()])
        .then(([importResponse, citiesResponse, membersResponse]) => {
          this.done = importResponse.data.imported ? importResponse.data : null
          this.cities = citiesResponse.data
          this.accounts = membersResponse.data
          this.isReady = true
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    chooseFile(event) {
      const chosen = event.target.files[0]
      // The same file can be chosen again after it was corrected
      event.target.value = ''
      if (!chosen) {
        return
      }
      this.fileError = ''
      this.importError = ''
      if (chosen.size > MAX_FILE_BYTES) {
        this.clearPreview()
        this.fileError = 'Fail on suurem kui 5 MB, see ei ole laekuri tabel.'
        return
      }
      this.isChecking = true
      chosen.arrayBuffer()
        .then(bytes => this.checkFile(new Blob([bytes]), chosen.name), () => {
          this.clearPreview()
          this.fileError = 'Faili ei saanud lugeda. Kui see on Excelis lahti, sulge see ja proovi uuesti.'
        })
        .finally(() => this.isChecking = false)
    },
    checkFile(file, fileName) {
      return AdminSheetImportService.preview(file)
        .then(response => {
          this.file = file
          this.fileName = fileName
          this.choices = keepChoices(this.choices, response.data.members)
          this.preview = response.data
        })
        .catch(error => {
          this.clearPreview()
          this.fileError = getErrorMessageFor(error)
          this.reloadIfImported(error)
        })
    },
    // The old file's result must not be taken for the new one's; the choices wait for a correct file
    clearPreview() {
      this.preview = null
      this.file = null
      this.fileName = ''
    },
    importSheet() {
      this.isConfirmOpen = false
      this.isImporting = true
      this.importError = ''
      AdminSheetImportService.importSheet(this.file, importRequest(this.preview, this.choices))
        .then(response => {
          this.done = response.data
          this.clearPreview()
          window.scrollTo(0, 0)
        })
        .catch(error => {
          this.importError = getErrorMessageFor(error)
          this.reloadIfImported(error)
        })
        .finally(() => this.isImporting = false)
    },
    // Another admin was faster
    reloadIfImported(error) {
      if (error.response && error.response.data && error.response.data.errorCode === ERROR_ALREADY_IMPORTED) {
        this.load()
      }
    },
    countsText(memberCount, claimCount, receiptCount) {
      return countsText(memberCount, claimCount, receiptCount)
    },
    differenceRow(difference) {
      return differenceRow(difference)
    },
    duplicateText(duplicate) {
      return duplicateText(duplicate)
    },
    formatDate(value, style) {
      return formatDate(value, style)
    },
    plural(count, singular, pluralForm) {
      return plural(count, singular, pluralForm)
    }
  },
  beforeMount() {
    this.load()
  }
}
</script>

<style scoped>
.section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.section > .text-muted {
  max-width: 860px;
}

.buttons {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 14px;
}

.file-name {
  overflow-wrap: anywhere;
  font-weight: 600;
}

summary {
  min-height: 32px;
  font-weight: 600;
  cursor: pointer;
}

.details-text {
  margin: 4px 0 10px;
}

.duplicates {
  max-height: 320px;
  margin: 0;
  padding-left: 34px;
  overflow-y: auto;
}
</style>
