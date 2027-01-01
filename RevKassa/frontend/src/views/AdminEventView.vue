<template>
  <main class="admin-page event-page">
    <router-link :to="{ name: 'admin-events' }" class="back-link">‹ Kõik üritused</router-link>

    <p v-if="isLoading && !event" class="text-muted" role="status">Laen üritust…</p>
    <p v-else-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <template v-else-if="event">
      <header class="event-header">
        <div class="event-title">
          <div class="title-row">
            <h1>{{ event.name }}</h1>
            <StatusPill v-bind="status" />
          </div>
          <p class="text-muted">{{ event.cityName }} · {{ formatDate(event.startsAt) }}<template v-if="event.location"> · {{ event.location }}</template></p>
          <p v-if="event.description" class="description">{{ event.description }}</p>
          <p v-if="mandatoryLevelNames" class="mandatory-line">Kohustuslik: {{ mandatoryLevelNames }}</p>
        </div>

        <div v-if="canEdit && event.editable" class="event-actions">
          <button v-if="event.status === 'PUBLISHED'" type="button" role="switch" class="signup-switch"
                  :class="{ 'signup-switch--on': event.signupOpen }" :aria-checked="event.signupOpen" :disabled="isBusy"
                  @click="toggleSignup">
            {{ event.signupOpen ? 'Registreerimine avatud' : 'Registreerimine suletud' }}
          </button>
          <button type="button" class="btn btn-secondary" @click="isEditOpen = !isEditOpen">Muuda andmeid</button>
          <button v-if="event.status === 'DRAFT'" type="button" class="btn btn-primary btn-action" @click="askAction('publish')">Avalda</button>
          <button v-if="event.status === 'PUBLISHED'" type="button" class="btn btn-secondary" :disabled="event.participantCount > 0"
                  :title="event.participantCount > 0 ? 'Osalejatega üritust ei saa mustandiks võtta' : ''" @click="askAction('unpublish')">
            Võta tagasi mustandiks
          </button>
          <button v-if="event.status === 'PUBLISHED'" type="button" class="btn btn-secondary" @click="askAction('close')">Märgi lõppenuks</button>
          <button type="button" class="btn btn-danger" @click="askAction('cancel')">Tühista üritus</button>
        </div>
      </header>

      <p v-if="canEdit && !event.editable" class="card text-muted">{{ readOnlyText }}</p>
      <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
      <div v-if="isConflict" class="alert-danger conflict" role="alert">
        <span>Keegi muutis üritust vahepeal. Laadi uuesti ja tee muudatus siis.</span>
        <button type="button" class="btn btn-secondary" @click="load">Laadi uuesti</button>
      </div>
      <p v-else-if="errorMessage" class="alert-danger" role="alert">{{ errorMessage }}</p>

      <section v-if="isEditOpen" class="panel" aria-label="Muuda andmeid">
        <EventForm :event="event" :is-saving="isBusy" @event-save="saveDetails" @event-cancel="isEditOpen = false" />
      </section>

      <!-- Segments, the same on a phone and a desktop -->
      <div class="segments" role="tablist" aria-label="Ürituse osad">
        <button v-for="segment in segments" :key="segment.id" type="button" role="tab" class="segment"
                :class="{ 'segment--active': tab === segment.id }" :aria-selected="tab === segment.id" @click="tab = segment.id">
          {{ segment.label }}
        </button>
      </div>

      <EventParticipants v-if="tab === 'people'" :event="event" :can-edit="canEdit" @event-updated="setEvent" />
      <EventFeesTable v-if="tab === 'fees'" :event="event" :can-edit="canEdit" @event-saved="setEvent" @event-reload="load" />
      <div v-if="tab === 'budget'" class="budget-layout" :class="{ 'budget-layout--with-assistant': isAssistantShown }">
        <EventBudget :event-id="event.eventId" :budget="event.budget" :editable="canEdit && event.status !== 'CANCELLED'"
                     @event-budget-changed="setBudget" />
        <AssistantPanel v-if="isAssistantShown" :event-id="event.eventId" :editable="canEdit && event.status !== 'CANCELLED'"
                        @event-budget-changed="setBudget" />
      </div>
    </template>

    <ConfirmModal v-if="pendingAction" :title="actionTexts[pendingAction].title" :text="actionText" :is-busy="isBusy"
                  :is-danger="pendingAction === 'cancel'" :confirm-label="actionTexts[pendingAction].confirm"
                  @event-confirm="runAction" @event-cancel="pendingAction = null" />
  </main>
</template>

<script>
import AdminEventService from '@/api-services/AdminEventService'
import AdminAssistantService from '@/api-services/AdminAssistantService'
import AssistantPanel from '@/components/common/AssistantPanel.vue'
import StatusPill from '@/components/common/StatusPill.vue'
import EventBudget from '@/components/forms/EventBudget.vue'
import EventFeesTable from '@/components/forms/EventFeesTable.vue'
import EventForm from '@/components/forms/EventForm.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import EventParticipants from '@/components/tables/EventParticipants.vue'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { EVENT_STATUS } from '@/utils/eventFees'
import { formatDate, formatEuro, plural } from '@/utils/format'

const HTTP_CONFLICT = 409

export default {
  name: 'AdminEventView',
  components: { AssistantPanel, ConfirmModal, EventBudget, EventFeesTable, EventForm, EventParticipants, StatusPill },
  data() {
    return {
      event: null,
      isLoading: false,
      loadError: '',
      isBusy: false,
      errorMessage: '',
      successMessage: '',
      isConflict: false,
      isEditOpen: false,
      // The AI assistant is shown only when the server has it switched on (B31)
      isAssistantEnabled: false,
      tab: 'people',
      segments: [
        { id: 'people', label: 'Osalejad' },
        { id: 'fees', label: 'Tasud' },
        { id: 'budget', label: 'Eelarve' }
      ],
      pendingAction: null,
      actionTexts: {
        publish: { title: 'Avaldada üritus?', confirm: 'Avalda', done: 'Üritus avaldatud: liikmed näevad seda.' },
        unpublish: { title: 'Võtta tagasi mustandiks?', confirm: 'Võta tagasi', done: 'Üritus on jälle mustand.' },
        close: { title: 'Märkida üritus lõppenuks?', confirm: 'Märgi lõppenuks', done: 'Üritus on lõppenud.' },
        cancel: { title: 'Tühistada üritus?', confirm: 'Tühista üritus', done: 'Üritus tühistatud.' }
      }
    }
  },
  computed: {
    eventId() {
      return Number(this.$route.params.id)
    },
    // In the event's own city: a link from the logs may lead to another one than the menu shows
    canEdit() {
      return canEdit('EVENTS', this.event.cityId)
    },
    // Asking counts as a change
    isAssistantShown() {
      return this.isAssistantEnabled && this.canEdit
    },
    status() {
      return EVENT_STATUS[this.event.status]
    },
    // Closing charges what is left; cancelling deletes the claims of what was charged
    actionText() {
      const event = this.event
      switch (this.pendingAction) {
        case 'publish':
          return 'Liikmed näevad üritust rakenduses. Registreeruda saavad nad siis, kui avad registreerimise.'
            + (this.mandatoryLevelNames ? ' Kohustuslike tasemete (' + this.mandatoryLevelNames + ') aktiivsed liikmed lisatakse kohe osalejateks.' : '')
        case 'unpublish':
          return 'Liikmed ei näe üritust enam. Seda saab teha ainult siis, kui osalejaid pole.'
        case 'close':
          return (event.unchargedCount > 0
            ? 'Võtmata tasud (' + plural(event.unchargedCount, 'osaleja', 'osalejat') + ', ' + formatEuro(event.unchargedCents) + ') lisatakse osalejatele nõuetena. '
            : '') + 'Pärast seda üritust ja osalejaid muuta ei saa; eelarve tegelikke summasid saab veel sisestada.'
        case 'cancel':
          return 'Liikmed ei näe üritust enam. Juba võetud osalustasude nõuded kustutatakse; makstud raha jääb osalejate saldodele. Tühistamist tagasi võtta ei saa.'
        default:
          return ''
      }
    },
    // "Täisliige, Noorliige" from the fee table, which lists every level
    mandatoryLevelNames() {
      const levels = this.event.feePeriods.length > 0 ? this.event.feePeriods[0].fees : []
      return this.event.mandatoryLevelIds
        .map(levelId => (levels.find(level => level.levelId === levelId) || {}).levelName)
        .filter(name => name)
        .join(', ')
    },
    readOnlyText() {
      return this.event.status === 'CANCELLED'
        ? 'Üritus on tühistatud: midagi ei saa enam muuta.'
        : 'Üritus on lõppenud: osalejaid ja tasusid muuta ei saa. Eelarve tegelikke summasid saab veel sisestada.'
    }
  },
  methods: {
    load() {
      this.isLoading = true
      this.isConflict = false
      this.errorMessage = ''
      AdminEventService.getEvent(this.eventId)
        .then(response => this.event = response.data)
        .catch(error => this.loadError = error.response && error.response.status === 404 ? 'Sellist üritust ei leitud.' : getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    askAction(action) {
      this.pendingAction = action
      this.clearMessages()
    },
    runAction() {
      const action = this.pendingAction
      this.run(AdminEventService.changeStatus(this.event.eventId, action), this.actionTexts[action].done)
        .finally(() => this.pendingAction = null)
    },
    toggleSignup() {
      const open = !this.event.signupOpen
      this.run(AdminEventService.updateEvent(this.event.eventId, this.updateRequest(this.event, { signupOpen: open })),
        open ? 'Registreerimine avatud: liikmed saavad ise registreeruda.' : 'Registreerimine suletud.')
    },
    saveDetails(details) {
      this.run(AdminEventService.updateEvent(this.event.eventId, this.updateRequest(this.event, details)), 'Andmed salvestatud.')
        .then(() => this.isEditOpen = false)
    },
    setEvent(event) {
      this.event = event
    },
    setBudget(budget) {
      this.event = { ...this.event, budget: budget }
    },
    run(request, successMessage) {
      this.isBusy = true
      this.clearMessages()
      return request
        .then(response => {
          this.event = response.data
          this.successMessage = successMessage
        })
        .catch(error => {
          if (error.response && error.response.status === HTTP_CONFLICT) {
            this.isConflict = true
            return
          }
          this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error)
        })
        .finally(() => this.isBusy = false)
    },
    updateRequest(event, changes) {
      return {
        name: event.name,
        startsAt: event.startsAt,
        location: event.location,
        description: event.description,
        signupOpen: event.signupOpen,
        version: event.version,
        ...changes
      }
    },
    clearMessages() {
      this.successMessage = ''
      this.errorMessage = ''
      this.isConflict = false
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    }
  },
  beforeMount() {
    this.load()
    AdminAssistantService.getStatus()
      .then(response => this.isAssistantEnabled = response.data.enabled)
      .catch(() => {
        // Optional: without the status the page works, just without the assistant
      })
  }
}
</script>

<style scoped>
.mandatory-line {
  font-weight: 600;
  color: var(--color-gold);
}

.event-page {
  max-width: 1100px;
}

.back-link {
  align-self: flex-start;
  min-height: var(--touch-min);
  display: inline-flex;
  align-items: center;
  text-decoration: none;
}

.event-header {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 16px;
}

.event-title {
  flex: 1 1 360px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.description {
  max-width: 640px;
  white-space: pre-line;
}

.event-actions {
  flex: 0 1 auto;
  display: flex;
  flex-wrap: wrap;
  align-content: flex-start;
  justify-content: flex-end;
  gap: 8px;
}

.btn-action {
  min-height: var(--touch-min);
  font-size: 17px;
}

.signup-switch {
  min-height: var(--touch-min);
  padding: 0 16px;
  border-radius: 999px;
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text-muted);
  font-weight: 700;
}

.signup-switch--on {
  border-color: var(--color-accent);
  color: #BDEBCB;
}

.conflict {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.budget-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.budget-layout--with-assistant {
  grid-template-columns: minmax(0, 1.6fr) minmax(300px, 1fr);
}

.segments {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  max-width: 520px;
  padding: 4px;
  gap: 4px;
  border-radius: var(--radius-md);
  background: var(--color-surface);
  border: 1px solid var(--color-line);
}

.segment {
  min-height: var(--touch-min);
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--color-text);
  font-weight: 600;
}

.segment--active {
  background: var(--color-primary);
}

@media (max-width: 1023px) {
  .budget-layout--with-assistant {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 767px) {
  .event-actions {
    justify-content: flex-start;
  }

  .segments {
    max-width: none;
  }
}
</style>
