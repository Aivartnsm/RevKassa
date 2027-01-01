<template>
  <!-- What each member bought at the bar in a month, to paste into the sheet as claims "Baar kk-aaaa" -->
  <section class="card bar" aria-labelledby="bar-title">
    <h2 id="bar-title">Baari kuusummad tabelisse</h2>
    <p class="text-muted">
      Kui liige maksab baarivõla pangas, tekib tabelis ettemaks, sest baarioste seal pole. Selle vältimiseks lisa kuu lõppedes iga liikme
      baari summa lehele "Nõuded". Lisa iga kuu ainult üks kord: võrdlus tunneb need read ära ega impordi neid.
    </p>
    <label class="field">
      Kuu
      <select v-model="month" class="input-compact month" @change="load">
        <option v-for="option in months" :key="option" :value="option">{{ monthText(option) }}</option>
      </select>
    </label>
    <p v-if="isLoading" class="text-muted" role="status">Laen…</p>
    <p v-else-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>
    <p v-else-if="barMonths.length === 0" class="text-muted">Sel kuul baarioste saldolt pole.</p>
    <template v-else>
      <ul class="sums">
        <li v-for="bar in barMonths" :key="bar.memberId">
          <span class="who">{{ bar.registerName || bar.memberName }}<span v-if="!bar.registerName" class="text-muted"> – registrinime pole, ei kopeerita</span></span>
          <strong>{{ formatEuro(bar.amountCents) }}</strong>
        </li>
      </ul>
      <CopyButton v-if="pasteText" :label="'Kopeeri read (' + copiedCount + ')'" :text="pasteText" />
    </template>
  </section>
</template>

<script>
import AdminSheetImportService from '@/api-services/AdminSheetImportService'
import CopyButton from '@/components/common/CopyButton.vue'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro, formatMonth } from '@/utils/format'
import { barPasteText, finishedMonths } from '@/utils/sheetCheck'

export default {
  name: 'SheetBarMonths',
  components: { CopyButton },
  data() {
    const months = finishedMonths()
    return {
      months: months,
      month: months[0],
      barMonths: [],
      isLoading: false,
      loadError: ''
    }
  },
  computed: {
    pasteText() {
      return barPasteText(this.barMonths)
    },
    copiedCount() {
      return this.barMonths.filter(bar => bar.registerName).length
    }
  },
  methods: {
    load() {
      const month = this.month
      this.isLoading = true
      this.loadError = ''
      AdminSheetImportService.getBarMonths(month)
        .then(response => this.finish(month, response.data, ''))
        .catch(error => this.finish(month, [], getErrorMessageFor(error)))
    },
    // A slower answer for a month chosen before must not replace the new one's
    finish(month, barMonths, loadError) {
      if (this.month !== month) {
        return
      }
      this.barMonths = barMonths
      this.loadError = loadError
      this.isLoading = false
    },
    monthText(month) {
      return formatMonth(month, 'long')
    },
    formatEuro(cents) {
      return formatEuro(cents)
    }
  },
  beforeMount() {
    this.load()
  }
}
</script>

<style scoped>
.bar {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.bar > .text-muted {
  max-width: 860px;
}

.month {
  width: 100%;
  max-width: 220px;
}

.sums {
  max-width: 520px;
  max-height: 320px;
  margin: 0;
  padding: 0;
  list-style: none;
  overflow-y: auto;
}

.sums li {
  padding: 6px 0;
  display: flex;
  justify-content: space-between;
  gap: 12px;
  border-bottom: 1px solid var(--color-line);
}

.who {
  overflow-wrap: anywhere;
}
</style>
