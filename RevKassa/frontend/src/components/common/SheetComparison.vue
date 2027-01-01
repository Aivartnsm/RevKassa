<template>
  <!-- The sheet used beside the app after the import: compare, take rows over, and end it -->
  <p v-if="done.parallelEndedAt" class="card" role="status">
    Paralleelne kasutus on lõpetatud: {{ formatDate(done.parallelEndedAt, 'dateTime') }}, {{ done.parallelEndedBy }}. Nüüd kehtib ainult rakendus.
  </p>

  <template v-else>
    <section class="card section" aria-labelledby="compare-title">
      <h2 id="compare-title">Võrdle uue tabeliga</h2>
      <p class="text-muted">
        Kuni laekur kasutab ka tabelit, laadi see aeg-ajalt uuesti alla (Fail → Laadi alla → Microsoft Excel) ja vali siin.
        Võrdlemine ei muuda rakenduses ega tabelis midagi.
      </p>
      <input ref="fileInput" class="visually-hidden" type="file" accept=".xlsx" aria-label="Vali uus laekuri tabel" tabindex="-1" @change="chooseFile">
      <div class="buttons">
        <button type="button" class="btn" :class="check ? 'btn-secondary' : 'btn-primary'" :disabled="isBusy" @click="$refs.fileInput.click()">
          {{ check ? 'Vali uus fail' : 'Vali fail' }}
        </button>
        <button v-if="check" type="button" class="btn btn-secondary" :disabled="isBusy" @click="compare(file, fileName)">Võrdle uuesti</button>
        <span v-if="isChecking" role="status">Võrdlen…</span>
        <span v-else-if="check" class="file-name">{{ fileName }}</span>
      </div>
      <p v-if="fileError" class="form-error" role="alert">{{ fileError }}</p>
    </section>

    <template v-if="check">
      <section ref="result" class="section" aria-labelledby="result-title">
        <h2 id="result-title">Tulemus</h2>
        <p v-if="takenMessage" class="form-success" role="status">{{ takenMessage }}</p>
        <p v-if="isMatching" class="form-success" role="status">Kõik klapib: rakenduses on samad read, saldod ja kuud nagu tabelis.</p>
        <template v-else>
          <FigureTiles :figures="figures" />
          <p class="text-muted">Märgi read, mis peavad olema nii nagu tabelis, ja vajuta all "Võta üle". Märkimata read jäävad rakenduses nii, nagu on.</p>
        </template>
      </section>

      <section v-if="check.problems.length > 0" class="section" aria-labelledby="unread-title">
        <h3 id="unread-title">Tabelis on ridu, mida ei saa lugeda</h3>
        <p class="alert-danger">Ridu ei saa üle võtta enne, kui need on tabelis parandatud. Seni võivad need paista allpool valesti "ainult rakenduses" olevana.</p>
        <SheetProblems :problems="check.problems" />
      </section>

      <section v-if="check.onlyInSheet.length > 0" class="section" aria-labelledby="only-sheet-title">
        <h3 id="only-sheet-title">Ainult tabelis ({{ check.summary.onlyInSheetCount }})</h3>
        <p class="text-muted">Märgitud read lisatakse rakendusse. Linna saab enne muuta.</p>
        <SheetCheckRows :key="'sheet' + checkNumber" :rows="check.onlyInSheet" :total-count="check.summary.onlyInSheetCount" all-label="Lisa kõik" v-bind="choosing"
                        @event-choose="choose" @event-city="chooseCity" />
      </section>

      <section v-if="check.changed.length > 0" class="section" aria-labelledby="changed-title">
        <h3 id="changed-title">Muudetud ({{ check.summary.changedCount }})</h3>
        <p class="text-muted">Näha on tabeli väärtused; "enne" on see, mis on praegu rakenduses. Märgitud read muudetakse rakenduses tabeli järgi.</p>
        <SheetCheckRows :key="'changed' + checkNumber" :rows="check.changed" :total-count="check.summary.changedCount" all-label="Muuda kõik" v-bind="choosing"
                        @event-choose="choose" />
      </section>

      <section v-if="check.onlyInApp.length > 0" class="section" aria-labelledby="only-app-title">
        <h3 id="only-app-title">Ainult rakenduses ({{ check.summary.onlyInAppCount }})</h3>
        <p class="text-muted">
          Need on tabelis kustutatud või lisatud ainult rakendusse. <strong>Märgitud read kustutatakse rakendusest.</strong>
          Märkimata read saab kopeerida ja tabelisse kleepida.
        </p>
        <SheetCheckRows :key="'app' + checkNumber" :rows="check.onlyInApp" :total-count="check.summary.onlyInAppCount" all-label="Kustuta kõik" v-bind="choosing"
                        @event-choose="choose" />
        <CopyButton v-if="copiedClaims.length > 0" :label="'Kopeeri nõuded (' + copiedClaims.length + ')'" :text="pasteText(copiedClaims)" />
        <CopyButton v-if="copiedReceipts.length > 0" :label="'Kopeeri laekumised (' + copiedReceipts.length + ')'" :text="pasteText(copiedReceipts)" />
      </section>

      <section v-if="check.reorderedMembers.length > 0" class="section" aria-labelledby="order-title">
        <h3 id="order-title">Teises järjekorras ({{ check.summary.orderCount }})</h3>
        <p class="text-muted">
          Nende liikmete read on tabelis teises järjekorras, seega katab sama raha seal teisi nõudeid. Iga ülevõtmine seab ka järjekorra tabeli järgi.
        </p>
        <p class="card names">{{ check.reorderedMembers.join(' · ') }}</p>
      </section>

      <section v-if="check.balances.length > 0" class="section" aria-labelledby="balances-title">
        <h3 id="balances-title">Saldo erineb ({{ check.summary.balanceCount }})</h3>
        <p class="text-muted">Ilma baarita, kõik linnad kokku. Tavaliselt kaob erinevus, kui ülal olevad read on korras.</p>
        <SheetDifferencesTable :rows="balanceRows" />
      </section>

      <section v-if="check.months.length > 0" class="section" aria-labelledby="months-title">
        <h3 id="months-title">Kuu summad erinevad ({{ check.summary.monthCount }})</h3>
        <SheetDifferencesTable :rows="monthRows" />
      </section>

      <section v-if="check.barMonths.length > 0" class="section" aria-labelledby="bar-months-title">
        <h3 id="bar-months-title">Baari kuusumma erineb ({{ check.summary.barCount }})</h3>
        <p class="text-muted">Paranda summa tabelis: rakenduses on ostud ise ja neid siit ei muudeta.</p>
        <SheetDifferencesTable :rows="barRows" />
      </section>

      <section v-if="hasRows || check.reorderedMembers.length > 0" class="card section" aria-labelledby="take-title">
        <h2 id="take-title">Võta tabelist üle</h2>
        <p>{{ chosen.length > 0 ? 'Märgitud: ' + chosenCounts + '.' : 'Ühtegi rida pole märgitud.' }}</p>
        <p v-if="chosen.length > maxTakenRows" class="form-error">Korraga saab üle võtta kuni {{ maxTakenRows }} rida.</p>
        <p v-if="takeError" class="alert-danger" role="alert">{{ takeError }}</p>
        <div class="buttons">
          <button type="button" class="btn btn-primary" :disabled="!canTakeOver" @click="isTakeConfirmOpen = true">{{ takeLabel }}</button>
          <span v-if="isTaking" role="status">Võtan üle… ära sulge lehte.</span>
        </div>
      </section>
    </template>

    <SheetBarMonths />
  </template>

  <section v-if="checks.length > 0 || checksError" class="section" aria-labelledby="checks-title">
    <h2 id="checks-title">Varasemad võrdlused</h2>
    <p v-if="checksError" class="alert-danger" role="alert">{{ checksError }}</p>
    <ul v-else class="card checks">
      <li v-for="(summary, index) in checks" :key="index">
        <span class="nowrap">{{ formatDate(summary.checkedAt, 'dateTime') }}</span>
        <StatusPill :label="String(summary.differenceCount)" :tone="summary.differenceCount === 0 ? 'brand' : 'neutral'" />
        <span>{{ summaryText(summary) }} <span class="text-muted">· {{ summary.checkedBy }}</span></span>
      </li>
    </ul>
  </section>

  <section v-if="!done.parallelEndedAt" class="card section" aria-labelledby="end-title">
    <h2 id="end-title">Lõpeta paralleelne kasutus</h2>
    <p class="text-muted">Kui numbrid klapivad ja laekur tabelit enam ei kasuta. Pärast seda ei saa tabeliga enam võrrelda ega sealt ridu üle võtta.</p>
    <p v-if="endError" class="alert-danger" role="alert">{{ endError }}</p>
    <div class="buttons">
      <button type="button" class="btn btn-secondary" :disabled="isBusy" @click="isEndConfirmOpen = true">Lõpeta paralleelne kasutus</button>
    </div>
  </section>

  <ConfirmModal v-if="isTakeConfirmOpen" title="Võtta tabelist üle?" :text="takeConfirmText" confirm-label="Võta üle" :is-danger="deletedCount > 0"
                @event-confirm="takeOver" @event-cancel="isTakeConfirmOpen = false" />
  <ConfirmModal v-if="isEndConfirmOpen" title="Lõpetada paralleelne kasutus?" :text="endConfirmText" confirm-label="Lõpeta" is-danger
                @event-confirm="endParallelUse" @event-cancel="isEndConfirmOpen = false" />
</template>

<script>
import AdminSheetImportService from '@/api-services/AdminSheetImportService'
import CopyButton from '@/components/common/CopyButton.vue'
import FigureTiles from '@/components/common/FigureTiles.vue'
import SheetBarMonths from '@/components/common/SheetBarMonths.vue'
import SheetProblems from '@/components/common/SheetProblems.vue'
import StatusPill from '@/components/common/StatusPill.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import SheetCheckRows from '@/components/tables/SheetCheckRows.vue'
import SheetDifferencesTable from '@/components/tables/SheetDifferencesTable.vue'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, plural } from '@/utils/format'
import {
  allRows, balanceRows, barRows, chosenRows, countsOfRows, keepChosen, MAX_TAKEN_ROWS, monthRows, pasteText, rowKey, summaryText, takeOverRequest
} from '@/utils/sheetCheck'
import { MAX_FILE_BYTES } from '@/utils/sheetImport'

const ERROR_PARALLEL_USE_ENDED = 180

export default {
  name: 'SheetComparison',
  components: { ConfirmModal, CopyButton, FigureTiles, SheetBarMonths, SheetCheckRows, SheetDifferencesTable, SheetProblems, StatusPill },
  props: {
    // The finished import
    done: {
      type: Object,
      required: true
    },
    // The active ones
    cities: {
      type: Array,
      required: true
    }
  },
  // event-ended: the import with the time it ended; event-reload: another admin has ended it
  emits: ['event-ended', 'event-reload'],
  data() {
    return {
      checks: [],
      checksError: '',
      // A copy in memory: the same bytes are sent again with the chosen rows
      file: null,
      fileName: '',
      fileError: '',
      isChecking: false,
      check: null,
      // Grows with each comparison, so the tables start from the beginning
      checkNumber: 0,
      chosenKeys: [],
      cityIds: {},
      isTakeConfirmOpen: false,
      isTaking: false,
      takeError: '',
      takenMessage: '',
      isEndConfirmOpen: false,
      isEnding: false,
      endError: '',
      maxTakenRows: MAX_TAKEN_ROWS
    }
  },
  computed: {
    isBusy() {
      return this.isChecking || this.isTaking || this.isEnding
    },
    isMatching() {
      return this.check.summary.differenceCount === 0 && this.check.canTakeOver
    },
    figures() {
      const summary = this.check.summary
      return [
        { label: 'Ainult tabelis', value: summary.onlyInSheetCount },
        { label: 'Muudetud', value: summary.changedCount },
        { label: 'Ainult rakenduses', value: summary.onlyInAppCount },
        { label: 'Saldo erineb', value: summary.balanceCount, isDebt: summary.balanceCount > 0 }
      ]
    },
    hasRows() {
      return allRows(this.check).length > 0
    },
    choosing() {
      return { chosenKeys: this.chosenKeys, cityIds: this.cityIds, cities: this.cities, isDisabled: this.isBusy || !this.check.canTakeOver }
    },
    chosen() {
      return chosenRows(this.check, this.chosenKeys)
    },
    deletedCount() {
      return this.chosen.filter(row => row.row === null).length
    },
    chosenCounts() {
      return countsOfRows(this.chosen, ['lisada', 'muuta', 'kustutada'])
    },
    // Without rows a take-over only puts the rows in the sheet's order
    canTakeOver() {
      return this.check.canTakeOver && !this.isBusy && this.chosen.length <= MAX_TAKEN_ROWS
        && (this.chosen.length > 0 || this.check.reorderedMembers.length > 0)
    },
    takeLabel() {
      return this.chosen.length === 0 && this.check.reorderedMembers.length > 0 ? 'Võta üle ainult järjekord' : 'Võta üle'
    },
    takeConfirmText() {
      return [
        this.chosen.length > 0 && 'Read rakenduses: ' + countsOfRows(this.chosen, ['lisatakse', 'muudetakse', 'kustutatakse']) + '.',
        this.deletedCount > 0 && 'Kustutatud ridu siit tagasi ei saa.',
        this.check.reorderedMembers.length > 0 && 'Järjekord seatakse tabeli järgi: ' + plural(this.check.summary.orderCount, 'liige', 'liiget') + '.',
        'Saldod arvutatakse uuesti. Tabel ei muutu.'
      ].filter(Boolean).join(' ')
    },
    endConfirmText() {
      const newest = this.checks[0]
      const state = !newest ? 'Tabelit pole pärast importi rakendusega võrreldud.'
        : newest.differenceCount > 0 && 'Viimases võrdluses (' + formatDate(newest.checkedAt, 'dateTime') + ') oli erinevusi: ' + newest.differenceCount + '.'
      return [state, 'Pärast seda ei saa tabeliga enam võrrelda ega sealt ridu üle võtta. Tagasi võtta ei saa.'].filter(Boolean).join(' ')
    },
    copiedClaims() {
      return this.unmarkedInApp('CLAIM')
    },
    copiedReceipts() {
      return this.unmarkedInApp('RECEIPT')
    },
    balanceRows() {
      return balanceRows(this.check.balances)
    },
    monthRows() {
      return monthRows(this.check.months)
    },
    barRows() {
      return barRows(this.check.barMonths)
    }
  },
  methods: {
    loadChecks() {
      AdminSheetImportService.getChecks()
        .then(response => {
          this.checks = response.data
          this.checksError = ''
        })
        .catch(error => this.checksError = getErrorMessageFor(error))
    },
    chooseFile(event) {
      const chosen = event.target.files[0]
      // The same file can be chosen again after it was corrected
      event.target.value = ''
      if (!chosen) {
        return
      }
      if (chosen.size > MAX_FILE_BYTES) {
        this.clearCheck()
        this.fileError = 'Fail on suurem kui 5 MB, see ei ole laekuri tabel.'
        return
      }
      this.isChecking = true
      chosen.arrayBuffer().then(bytes => this.compare(new Blob([bytes]), chosen.name), () => {
        this.isChecking = false
        this.clearCheck()
        this.fileError = 'Faili ei saanud lugeda. Kui see on Excelis lahti, sulge see ja proovi uuesti.'
      })
    },
    compare(file, fileName) {
      this.isChecking = true
      this.fileError = ''
      AdminSheetImportService.check(file)
        .then(response => {
          const isSameFile = this.check !== null && this.check.fileHash === response.data.fileHash
          this.file = file
          this.fileName = fileName
          this.showCheck(response.data, isSameFile ? keepChosen(this.chosenKeys, response.data) : [], isSameFile ? this.cityIds : {})
          this.takenMessage = ''
        })
        .catch(error => {
          this.clearCheck()
          this.fileError = getErrorMessageFor(error)
          this.reloadIfEnded(error)
        })
        .finally(() => this.isChecking = false)
    },
    showCheck(check, chosenKeys, cityIds) {
      this.check = check
      this.checkNumber++
      this.chosenKeys = chosenKeys
      this.cityIds = cityIds
      this.takeError = ''
      this.loadChecks()
    },
    // The old file's result must not be taken for the new one's
    clearCheck() {
      this.check = null
      this.file = null
      this.fileName = ''
      this.chosenKeys = []
      this.cityIds = {}
      this.takeError = ''
      this.takenMessage = ''
    },
    choose(keys, isChosen) {
      const others = this.chosenKeys.filter(key => !keys.includes(key))
      this.chosenKeys = isChosen ? [...others, ...keys] : others
    },
    chooseCity(key, cityId) {
      this.cityIds = { ...this.cityIds, [key]: cityId }
    },
    takeOver() {
      const taken = countsOfRows(this.chosen, ['lisatud', 'muudetud', 'kustutatud'])
      this.isTakeConfirmOpen = false
      this.isTaking = true
      this.takeError = ''
      AdminSheetImportService.takeOver(this.file, takeOverRequest(this.check, this.chosenKeys, this.cityIds))
        .then(response => {
          this.showCheck(response.data, [], {})
          this.takenMessage = taken ? 'Üle võetud: ' + taken + '.' : 'Järjekord on nüüd nagu tabelis.'
          this.$nextTick(() => this.$refs.result.scrollIntoView())
        })
        .catch(error => {
          this.takeError = getErrorMessageFor(error)
          this.reloadIfEnded(error)
        })
        .finally(() => this.isTaking = false)
    },
    endParallelUse() {
      this.isEndConfirmOpen = false
      this.isEnding = true
      this.endError = ''
      AdminSheetImportService.endParallelUse()
        .then(response => {
          this.$emit('event-ended', response.data)
          window.scrollTo(0, 0)
        })
        .catch(error => {
          this.endError = getErrorMessageFor(error)
          this.reloadIfEnded(error)
        })
        .finally(() => this.isEnding = false)
    },
    // Another admin was faster
    reloadIfEnded(error) {
      if (error.response && error.response.data && error.response.data.errorCode === ERROR_PARALLEL_USE_ENDED) {
        this.$emit('event-reload')
      }
    },
    // A row is either deleted from the app or copied to the sheet
    unmarkedInApp(kind) {
      return this.check.onlyInApp.filter(row => row.kind === kind && !this.chosenKeys.includes(rowKey(row)))
    },
    pasteText(rows) {
      return pasteText(rows)
    },
    summaryText(summary) {
      return summaryText(summary)
    },
    formatDate(value, style) {
      return formatDate(value, style)
    }
  },
  beforeMount() {
    this.loadChecks()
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

.names {
  max-height: 260px;
  overflow-y: auto;
}

.checks {
  max-height: 340px;
  margin: 0;
  list-style: none;
  overflow-y: auto;
}

.checks li {
  padding: 6px 0;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 12px;
}

.nowrap {
  white-space: nowrap;
}
</style>
