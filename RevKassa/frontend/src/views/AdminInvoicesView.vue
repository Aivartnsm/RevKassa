<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Arved</h1>
      <router-link v-if="canViewFees" :to="{ name: 'admin-fees' }" class="btn btn-secondary">Liikmemaks</router-link>
    </div>
    <p class="text-muted intro">
      Võlgnevad liikmed. Arve on e-kiri makse palvega – see ei muuda saldot. Liige maksab pangaülekandega, selgitusse
      „Arve &lt;number&gt;“, ja teatab maksest rakenduses nagu tavaliselt. Eelvalitud on need, kellele pole 7 päeva jooksul
      arvet saadetud.
    </p>

    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>
    <p v-if="sendError" class="alert-danger" role="alert">
      {{ sendError }}
      <AdminLink v-if="isPayeeMissing" :to="{ name: 'admin-organisation' }">Ühingu andmed</AdminLink>
    </p>
    <p v-if="resultSummary" class="form-success" role="status">{{ resultSummary }}</p>

    <p v-if="isLoading && candidates.length === 0" class="text-muted" role="status">Laen võlglasi…</p>
    <p v-else-if="candidates.length === 0 && !loadError" class="card text-muted">Kellelgi pole võlga. Arveid pole vaja saata.</p>

    <section v-else class="card candidates" aria-label="Võlglased">
      <div v-if="canEdit" class="select-tools">
        <button type="button" class="btn-link" @click="selectAll">Vali kõik</button>
        <button type="button" class="btn-link" @click="selectedIds = []">Tühjenda</button>
      </div>
      <div v-for="candidate in candidates" :key="candidate.memberId" class="candidate-row">
        <label class="candidate-check">
          <input v-if="canEdit" v-model="selectedIds" type="checkbox" :value="candidate.memberId" :aria-label="'Vali: ' + candidate.displayName">
          <span class="candidate-text">
            <span class="candidate-name">
              {{ candidate.displayName }}
              <StatusPill v-if="!candidate.active" label="endine liige" tone="muted" />
            </span>
            <span class="text-muted candidate-meta">{{ candidate.email || 'E-post puudub' }} · {{ lastInvoiceText(candidate) }}</span>
          </span>
        </label>
        <span class="candidate-actions">
          <span class="candidate-debt text-debt">{{ formatEuro(-candidate.balanceCents) }}</span>
          <button type="button" class="btn btn-secondary btn-small" :aria-label="'Eelvaade: ' + candidate.displayName"
                  @click="showPreview(candidate)">Eelvaade</button>
        </span>
        <p v-if="results[candidate.memberId]" class="candidate-result" :class="resultClass(results[candidate.memberId])">
          {{ resultText(results[candidate.memberId]) }}
        </p>
      </div>

      <div v-if="canEdit" class="send-bar">
        <span class="text-muted">{{ selectionText }}</span>
        <button type="button" class="btn btn-primary btn-send" :disabled="selectedIds.length === 0 || isSending" @click="isConfirmOpen = true">
          {{ sendLabel }}
        </button>
      </div>
    </section>

    <section v-if="preview" class="card preview" aria-labelledby="preview-title">
      <div class="preview-header">
        <h2 id="preview-title">Eelvaade · {{ preview.to }}</h2>
        <button type="button" class="btn btn-secondary btn-small" @click="preview = null">Sulge</button>
      </div>
      <p class="text-muted preview-meta">
        Teema: {{ preview.subject }} · tähtaeg {{ formatDate(preview.dueDate) }}. Number on järgmine vaba ja võib saatmisel
        olla suurem.
      </p>
      <div class="preview-switch" role="tablist" aria-label="Eelvaate kuju">
        <button type="button" role="tab" class="chip" :class="{ 'chip--active': previewMode === 'html' }"
                :aria-selected="previewMode === 'html'" @click="previewMode = 'html'">E-kiri</button>
        <button type="button" role="tab" class="chip" :class="{ 'chip--active': previewMode === 'text' }"
                :aria-selected="previewMode === 'text'" @click="previewMode = 'text'">Tekst</button>
      </div>
      <!-- The branded email exactly as sent. Sandboxed: no scripts run in it and it cannot touch this page.
           allow-same-origin only lets this page read its height. -->
      <iframe v-if="previewMode === 'html'" ref="previewFrame" class="preview-frame" sandbox="allow-same-origin"
              :srcdoc="preview.htmlBody" :title="'E-kirja eelvaade: ' + preview.to" @load="fitPreviewHeight"></iframe>
      <pre v-else class="preview-body">{{ preview.body }}</pre>
    </section>
    <p v-if="previewError" class="alert-danger" role="alert">{{ previewError }}</p>

    <section class="card history" aria-labelledby="history-title">
      <h2 id="history-title">Saadetud arved</h2>
      <p v-if="invoices.length === 0" class="text-muted">Arveid pole veel saadetud.</p>
      <InvoiceList :invoices="invoices" @event-updated="replaceInvoice" />
      <button v-if="hasMoreInvoices" type="button" class="btn btn-secondary" @click="loadInvoices(invoicePage + 1)">Laadi veel</button>
    </section>

    <ConfirmModal v-if="isConfirmOpen" :title="'Saada ' + selectedIds.length + (selectedIds.length === 1 ? ' arve?' : ' arvet?')"
                  :text="'Kokku ' + formatEuro(selectedTotalCents) + '. E-kirjad lähevad kohe teele; saldo ei muutu.'"
                  confirm-label="Saada kohe" :is-busy="isSending" @event-confirm="send" @event-cancel="isConfirmOpen = false" />
  </main>
</template>

<script>
import AdminInvoiceService from '@/api-services/AdminInvoiceService'
import AdminLink from '@/components/common/AdminLink.vue'
import StatusPill from '@/components/common/StatusPill.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import InvoiceList from '@/components/tables/InvoiceList.vue'
import { canEdit, canView } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro } from '@/utils/format'

const PAYMENT_DETAILS_NOT_SET = 131
const SKIP_REASONS = {
  NOT_IN_DEBT: 'Jäetud vahele: võlga enam pole.',
  MEMBER_NOT_FOUND: 'Jäetud vahele: liiget ei leitud.',
  NO_EMAIL: 'Jäetud vahele: liikmel pole e-posti aadressi.',
  ERROR: 'Ootamatu viga, midagi ei salvestatud – saada uuesti.'
}

export default {
  name: 'AdminInvoicesView',
  components: { AdminLink, ConfirmModal, InvoiceList, StatusPill },
  data() {
    return {
      canEdit: canEdit('INVOICES'),
      canViewFees: canView('FEES'),
      candidates: [],
      selectedIds: [],
      isLoading: false,
      loadError: '',
      isConfirmOpen: false,
      isSending: false,
      sendError: '',
      isPayeeMissing: false,
      // memberId → result of the last send
      results: {},
      resultSummary: '',
      preview: null,
      // 'html': the branded email as members see it; 'text': its plain text version
      previewMode: 'html',
      previewError: '',
      invoices: [],
      invoicePage: 0,
      hasMoreInvoices: false
    }
  },
  computed: {
    selectedTotalCents() {
      return this.candidates
        .filter(candidate => this.selectedIds.includes(candidate.memberId))
        .reduce((sum, candidate) => sum - candidate.balanceCents, 0)
    },
    selectionText() {
      return 'Valitud ' + this.selectedIds.length + ' / ' + this.candidates.length + ' · kokku ' + formatEuro(this.selectedTotalCents)
    },
    sendLabel() {
      return 'Saada ' + this.selectedIds.length + (this.selectedIds.length === 1 ? ' arve' : ' arvet')
    }
  },
  methods: {
    // The default selection comes from the server: nobody who got an invoice in the last 7 days
    loadCandidates(keepSelection = false) {
      this.isLoading = true
      this.loadError = ''
      return AdminInvoiceService.getCandidates()
        .then(response => {
          this.candidates = response.data
          if (!keepSelection) {
            this.selectedIds = response.data.filter(candidate => candidate.defaultSelected).map(candidate => candidate.memberId)
          }
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    loadInvoices(page) {
      AdminInvoiceService.getInvoices(page)
        .then(response => {
          this.invoices = page === 0 ? response.data.invoices : [...this.invoices, ...response.data.invoices]
          this.invoicePage = response.data.page
          this.hasMoreInvoices = response.data.hasMore
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
    },
    selectAll() {
      this.selectedIds = this.candidates.map(candidate => candidate.memberId)
    },
    // The frame grows to the email's height, so the page scrolls instead of the frame
    fitPreviewHeight() {
      const frame = this.$refs.previewFrame
      if (frame && frame.contentDocument) {
        frame.style.height = frame.contentDocument.documentElement.scrollHeight + 'px'
      }
    },
    showPreview(candidate) {
      this.previewError = ''
      AdminInvoiceService.getPreview(candidate.memberId)
        .then(response => this.preview = response.data)
        .catch(error => {
          this.preview = null
          this.previewError = this.messageFor(error)
        })
    },
    // Each member separately: one bad address does not stop the others
    send() {
      this.isSending = true
      this.sendError = ''
      this.isPayeeMissing = false
      this.resultSummary = ''
      AdminInvoiceService.sendInvoices(this.selectedIds)
        .then(response => {
          this.results = Object.fromEntries(response.data.map(result => [result.memberId, result]))
          this.resultSummary = this.summaryOf(response.data)
          this.selectedIds = []
          this.loadCandidates(true)
          this.loadInvoices(0)
        })
        .catch(error => this.handleSendError(error))
        .finally(() => {
          this.isSending = false
          this.isConfirmOpen = false
        })
    },
    replaceInvoice(updated) {
      this.invoices = this.invoices.map(invoice => (invoice.invoiceId === updated.invoiceId ? updated : invoice))
      const result = this.results[updated.memberId]
      if (result && result.invoice && result.invoice.invoiceId === updated.invoiceId) {
        this.results = { ...this.results, [updated.memberId]: { ...result, status: updated.status, invoice: updated } }
      }
      this.loadCandidates(true)
    },
    lastInvoiceText(candidate) {
      if (!candidate.lastInvoiceAt) {
        return 'arvet pole saadetud'
      }
      const status = candidate.lastInvoiceStatus === 'FAILED' ? ' (ebaõnnestus)' : ''
      return 'viimane arve ' + formatDate(candidate.lastInvoiceAt) + status
    },
    resultText(result) {
      if (result.status === 'SENT') {
        return 'Saadetud: arve ' + result.invoice.number
      }
      if (result.status === 'FAILED') {
        return 'Ebaõnnestus: ' + result.invoice.error + ' Arve ' + result.invoice.number + ' – saada uuesti allpool.'
      }
      return SKIP_REASONS[result.skipReason] || 'Jäetud vahele.'
    },
    resultClass(result) {
      return result.status === 'SENT' ? 'text-prepaid' : 'form-error'
    },
    summaryOf(results) {
      const count = status => results.filter(result => result.status === status).length
      const parts = ['Saadetud ' + count('SENT')]
      if (count('FAILED') > 0) {
        parts.push('ebaõnnestus ' + count('FAILED'))
      }
      if (count('SKIPPED') > 0) {
        parts.push('vahele jäetud ' + count('SKIPPED'))
      }
      return parts.join(' · ') + '.'
    },
    handleSendError(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      this.isPayeeMissing = errorCode === PAYMENT_DETAILS_NOT_SET
      this.sendError = this.isPayeeMissing
        ? 'Saaja nimi ja IBAN on seadistamata – arveid ei saadetud. Lisa need:'
        : this.messageFor(error)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formatDate(value) {
      return formatDate(value)
    },
    messageFor(error) {
      return error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error)
    }
  },
  beforeMount() {
    this.loadCandidates()
    this.loadInvoices(0)
  }
}
</script>

<style scoped>
.intro {
  max-width: 900px;
}

.candidates {
  display: flex;
  flex-direction: column;
}

.select-tools {
  display: flex;
  gap: 16px;
  padding-bottom: 6px;
}

.select-tools .btn-link {
  min-height: 36px;
  padding: 0;
}

.candidate-row {
  padding: 10px 0;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  border-top: 1px solid var(--color-line);
}

.candidate-check {
  flex: 1 1 260px;
  min-width: 0;
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 12px;
  cursor: pointer;
}

.candidate-check input {
  flex: 0 0 auto;
  width: 22px;
  height: 22px;
  accent-color: var(--color-primary);
}

.candidate-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.candidate-name {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.candidate-meta {
  font-size: 14px;
  overflow-wrap: anywhere;
}

.candidate-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 10px;
}

.candidate-debt {
  font-weight: 700;
}

.candidate-result {
  flex: 1 1 100%;
  padding-left: 34px;
  font-size: 14px;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}

.send-bar {
  padding-top: 12px;
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  border-top: 1px solid var(--color-line);
}

.btn-send {
  min-height: var(--touch-min);
  font-size: 17px;
}

.preview {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.preview-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}

.preview-header h2 {
  font-size: 18px;
  overflow-wrap: anywhere;
}

.preview-meta {
  font-size: 14px;
}

.preview-switch {
  display: flex;
  gap: 6px;
}

.chip {
  min-height: 40px;
  padding: 0 14px;
  border-radius: 999px;
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text);
  font-weight: 600;
}

.chip--active {
  border-color: var(--color-primary);
  background: var(--color-primary);
}

.preview-frame {
  width: 100%;
  height: 900px;
  border: 0;
  border-radius: var(--radius-md);
  background: #EEF1EF;
}

.preview-body {
  margin: 0;
  padding: 14px;
  overflow-x: auto;
  border-radius: var(--radius-md);
  background: var(--color-bg);
  font-size: 13px;
  line-height: 1.5;
  white-space: pre;
}

.history h2 {
  margin-bottom: 4px;
  font-size: 19px;
}

@media (max-width: 767px) {
  .btn-send {
    flex: 1 1 100%;
  }
}
</style>
