<template>
  <section class="card participants" aria-labelledby="participants-title">
    <div class="section-header">
      <h2 id="participants-title">Osalejad · {{ event.participantCount }}</h2>
      <button v-if="isEditable" type="button" class="btn btn-secondary" @click="openAddPanel">Lisa osalejaid</button>
    </div>

    <div class="totals">
      <span><span class="text-muted">Tasudest laekub</span> <strong>{{ formatEuro(event.feeIncomeCents) }}</strong></span>
      <span><span class="text-muted">Võtmata</span> <strong>{{ event.unchargedCount }} · {{ formatEuro(event.unchargedCents) }}</strong></span>
    </div>
    <div v-if="canAddMandatory" class="mandatory-notice">
      <span>{{ plural(event.missingMandatoryCount, 'kohustuslik liige', 'kohustuslikku liiget') }} pole veel osalejate seas.</span>
      <button type="button" class="btn btn-secondary" :disabled="isBusy" @click="addMandatory">Lisa puuduvad kohustuslikud</button>
    </div>
    <button v-if="canCharge" type="button" class="btn btn-primary charge-button" :disabled="isBusy" @click="isChargeConfirmOpen = true">
      Võta tasud ({{ plural(event.unchargedCount, 'osaleja', 'osalejat') }}, {{ formatEuro(event.unchargedCents) }})
    </button>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>

    <!-- Members to add: searchable, each with the fee they would get today -->
    <div v-if="isAddOpen" class="add-panel">
      <label class="field">
        Otsi liiget
        <input v-model.trim="search" class="input-compact" type="search" placeholder="nimi">
      </label>
      <p v-if="candidates.length === 0" class="text-muted">Kõik aktiivsed liikmed on juba osalejad.</p>
      <ul class="candidate-list">
        <li v-for="member in filteredCandidates" :key="member.memberId">
          <label class="candidate">
            <input v-model="selectedIds" type="checkbox" :value="member.memberId">
            <span class="candidate-name">{{ member.displayName }} <span class="text-muted">· {{ member.levelName }}</span></span>
            <span class="candidate-fee">{{ formatEuro(feeFor(member)) }}</span>
          </label>
        </li>
      </ul>
      <div class="add-actions">
        <span class="text-muted">Valitud {{ selectedIds.length }} · {{ formatEuro(selectedFeesCents) }}</span>
        <button type="button" class="btn btn-secondary" @click="isAddOpen = false">Loobu</button>
        <button type="button" class="btn btn-primary btn-add" :disabled="selectedIds.length === 0 || isBusy" @click="addSelected">
          Lisa {{ selectedIds.length }}
        </button>
      </div>
    </div>

    <p v-if="event.participants.length === 0" class="text-muted">Osalejaid veel pole.</p>
    <ul class="participant-list">
      <li v-for="participant in event.participants" :key="participant.memberId" class="participant-row"
          :class="{ 'participant-row--removed': participant.status === 'REMOVED' }">
        <div class="participant-main">
          <span class="participant-name">{{ participant.displayName }}</span>
          <span class="text-muted participant-meta">{{ participant.levelName }} · {{ participant.selfSignup ? 'ise' : 'lisas ' + participant.addedByName }}</span>
          <span class="participant-fee">{{ formatEuro(participant.feeCents) }}</span>
        </div>
        <div class="participant-status">
          <StatusPill v-if="participant.status === 'REMOVED'" label="Eemaldatud" tone="muted" />
          <StatusPill v-else-if="participant.charged" label="Võetud" tone="neutral" />
          <StatusPill v-else label="Võtmata" tone="muted" />
          <template v-if="isEditable && participant.status === 'ACTIVE' && editingId !== participant.memberId">
            <button type="button" class="btn btn-secondary btn-small" :aria-label="'Muuda tasu: ' + participant.displayName"
                    @click="startFeeEdit(participant)">Muuda tasu</button>
            <button type="button" class="btn btn-secondary btn-small" :aria-label="'Eemalda: ' + participant.displayName"
                    @click="participantToRemove = participant">Eemalda</button>
          </template>
        </div>
        <form v-if="editingId === participant.memberId" class="fee-edit" novalidate @submit.prevent="saveFee(participant)">
          <label class="field field--amount">
            Uus tasu (€)
            <input v-model="feeEdit.amount" class="input-compact" inputmode="decimal" :aria-invalid="feeEdit.error !== ''">
          </label>
          <label v-if="participant.charged" class="field field--note">
            Märkus (liige näeb seda oma ajaloos)
            <input v-model.trim="feeEdit.note" class="input-compact" maxlength="500" placeholder="nt sõpradele soodustus">
          </label>
          <div class="fee-edit-buttons">
            <button type="button" class="btn btn-secondary" @click="editingId = null">Loobu</button>
            <button type="submit" class="btn btn-primary btn-add" :disabled="isBusy">Salvesta</button>
          </div>
          <p v-if="feeEdit.error" class="form-error fee-edit-error" role="alert">{{ feeEdit.error }}</p>
        </form>
      </li>
    </ul>

    <ConfirmModal v-if="participantToRemove" title="Eemaldada osaleja?" :is-danger="true" :is-busy="isBusy"
                  :text="removeText" confirm-label="Eemalda" @event-confirm="remove" @event-cancel="participantToRemove = null" />
    <ConfirmModal v-if="isChargeConfirmOpen" title="Võtta tasud?" :is-busy="isBusy"
                  :text="plural(event.unchargedCount, 'osaleja saab', 'osalejat saavad') + ' nõude, kokku ' + formatEuro(event.unchargedCents) + '. Tähtaeg on ' + chargeDueDate + '. Hiljem lisatud osalejate tasud saab võtta uuesti.'"
                  confirm-label="Võta tasud" @event-confirm="charge" @event-cancel="isChargeConfirmOpen = false" />
  </section>
</template>

<script>
import AdminEventService from '@/api-services/AdminEventService'
import AdminMemberService from '@/api-services/AdminMemberService'
import StatusPill from '@/components/common/StatusPill.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import { dueDateFor } from '@/utils/claims'
import { todayInTallinn } from '@/utils/dateRanges'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { feeInPeriod, periodOn } from '@/utils/eventFees'
import { centsToEuroInput, formatDate, formatEuro, parseEuroInput, plural } from '@/utils/format'

const MAX_FEE_CENTS = 1000000

export default {
  name: 'EventParticipants',
  components: { ConfirmModal, StatusPill },
  props: {
    event: {
      type: Object,
      required: true
    },
    // The right to change events; the event itself may be closed (event.editable)
    canEdit: {
      type: Boolean,
      default: true
    }
  },
  // The event after any change (counts and income change too)
  emits: ['event-updated'],
  data() {
    return {
      members: [],
      isAddOpen: false,
      search: '',
      selectedIds: [],
      isBusy: false,
      errorMessage: '',
      successMessage: '',
      editingId: null,
      feeEdit: { amount: '', note: '', error: '' },
      participantToRemove: null,
      isChargeConfirmOpen: false
    }
  },
  computed: {
    isEditable() {
      return this.canEdit && this.event.editable
    },
    // Members who joined a mandatory level later, or a level made mandatory after publishing
    canAddMandatory() {
      return this.isEditable && this.event.status === 'PUBLISHED' && this.event.missingMandatoryCount > 0
    },
    canCharge() {
      return this.canEdit && this.event.status === 'PUBLISHED' && this.event.unchargedCount > 0
    },
    // Active members who are not active participants (a removed one can be added again)
    candidates() {
      const activeIds = this.event.participants.filter(participant => participant.status === 'ACTIVE').map(participant => participant.memberId)
      return this.members.filter(member => member.active && !activeIds.includes(member.memberId))
    },
    filteredCandidates() {
      const query = this.search.toLowerCase()
      return this.candidates.filter(member => member.displayName.toLowerCase().includes(query))
    },
    selectedFeesCents() {
      return this.candidates.filter(member => this.selectedIds.includes(member.memberId)).reduce((sum, member) => sum + this.feeFor(member), 0)
    },
    // The server counts it the same way from today
    chargeDueDate() {
      return formatDate(dueDateFor(todayInTallinn()))
    },
    removeText() {
      const participant = this.participantToRemove
      return participant.displayName + ' eemaldatakse üritusest.' + (participant.charged
        ? ' Tema tasu nõue kustutatakse; juba makstud raha jääb tema saldole.' : '')
    }
  },
  methods: {
    addMandatory() {
      const count = this.event.missingMandatoryCount
      this.isBusy = true
      this.errorMessage = ''
      this.successMessage = ''
      AdminEventService.addMandatoryParticipants(this.event.eventId)
        .then(response => {
          this.successMessage = 'Lisatud: ' + plural(count, 'liige', 'liiget') + '.'
          this.$emit('event-updated', response.data)
        })
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isBusy = false)
    },
    openAddPanel() {
      this.isAddOpen = true
      this.search = ''
      this.selectedIds = []
      this.clearMessages()
      if (this.members.length === 0) {
        AdminMemberService.getMembers()
          .then(response => this.members = response.data)
          .catch(error => this.errorMessage = getErrorMessageFor(error))
      }
    },
    addSelected() {
      this.run(AdminEventService.addParticipants(this.event.eventId, this.selectedIds), response => {
        const skipped = response.data.skipped.length
        this.successMessage = 'Lisatud ' + (this.selectedIds.length - skipped) + '.' + (skipped > 0 ? ' ' + skipped + ' jäeti vahele (juba osaleja või mitteaktiivne).' : '')
        this.isAddOpen = false
        this.$emit('event-updated', response.data.event)
      })
    },
    startFeeEdit(participant) {
      this.editingId = participant.memberId
      this.feeEdit = { amount: centsToEuroInput(participant.feeCents), note: '', error: '' }
      this.clearMessages()
    },
    // A charged fee's claim changes too, with the note
    saveFee(participant) {
      const feeCents = parseEuroInput(this.feeEdit.amount)
      if (feeCents === null || feeCents > MAX_FEE_CENTS) {
        this.feeEdit.error = 'Sisesta tasu eurodes, nt 15,00 (0 = tasuta).'
        return
      }
      const note = this.feeEdit.note === '' ? null : this.feeEdit.note
      this.run(AdminEventService.updateParticipantFee(this.event.eventId, participant.memberId, feeCents, note), response => {
        this.successMessage = participant.displayName + ': tasu nüüd ' + formatEuro(feeCents) + '.'
        this.editingId = null
        this.$emit('event-updated', response.data)
      })
    },
    remove() {
      const participant = this.participantToRemove
      this.run(AdminEventService.removeParticipant(this.event.eventId, participant.memberId), response => {
        this.successMessage = participant.displayName + ' eemaldatud.'
        this.participantToRemove = null
        this.$emit('event-updated', response.data)
      }, () => this.participantToRemove = null)
    },
    charge() {
      const cents = this.event.unchargedCents
      this.run(AdminEventService.changeStatus(this.event.eventId, 'charge'), response => {
        this.successMessage = 'Tasud võetud: osalejatele lisati nõuded, kokku ' + formatEuro(cents) + '.'
        this.isChargeConfirmOpen = false
        this.$emit('event-updated', response.data)
      }, () => this.isChargeConfirmOpen = false)
    },
    // The fee a member would get if added today: their level in the price period in force today
    feeFor(member) {
      // 30-klubi members take part for free
      return member.flatFeeClub ? 0 : feeInPeriod(periodOn(this.event.feePeriods, todayInTallinn()), member.levelId)
    },
    run(request, onSuccess, onFailure = () => {}) {
      this.isBusy = true
      this.clearMessages()
      request
        .then(onSuccess)
        .catch(error => {
          this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error)
          onFailure()
        })
        .finally(() => this.isBusy = false)
    },
    clearMessages() {
      this.errorMessage = ''
      this.successMessage = ''
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    plural(count, singular, pluralForm) {
      return plural(count, singular, pluralForm)
    }
  }
}
</script>

<style scoped>
.mandatory-notice {
  padding: 12px;
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-gold);
}

.participants {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.section-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}

.section-header h2 {
  font-size: 19px;
}

.totals {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 24px;
}

.charge-button {
  align-self: flex-start;
  min-height: var(--touch-min);
  font-size: 17px;
}

.add-panel {
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-accent);
}

.add-panel .input-compact {
  width: 100%;
}

.candidate-list {
  max-height: 320px;
  overflow-y: auto;
  margin: 0;
  padding: 0;
  list-style: none;
}

.candidate {
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 12px;
  cursor: pointer;
}

.candidate input {
  width: 22px;
  height: 22px;
  accent-color: var(--color-primary);
}

.candidate-name {
  flex: 1 1 auto;
}

.candidate-fee {
  font-weight: 700;
}

.add-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  align-items: center;
  gap: 8px;
}

.add-actions .text-muted {
  margin-right: auto;
}

.btn-add {
  min-height: var(--touch-min);
  font-size: 17px;
}

.participant-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.participant-row {
  padding: 10px 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-top: 1px solid var(--color-line);
}

.participant-row--removed .participant-main {
  opacity: 0.55;
}

.participant-main,
.participant-status {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.participant-name {
  font-weight: 600;
}

.participant-meta {
  font-size: 14px;
}

.participant-fee {
  margin-left: auto;
  font-weight: 700;
}

.participant-status .btn-small:first-of-type {
  margin-left: auto;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}

.fee-edit {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 10px;
}

.fee-edit .input-compact {
  width: 100%;
}

.field--amount {
  flex: 0 1 140px;
}

.field--note {
  flex: 2 1 240px;
}

.fee-edit-buttons {
  display: flex;
  gap: 8px;
}

.fee-edit-error {
  flex: 1 1 100%;
  font-size: 14px;
}
</style>
