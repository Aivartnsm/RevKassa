<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Üritused</h1>
      <button v-if="canEdit" type="button" class="btn btn-primary btn-header" @click="isFormOpen = true">Uus üritus</button>
    </div>
    <p v-if="canEdit" class="text-muted intro">
      Loo üritus, määra osalustasu iga liikmetaseme jaoks ja ava registreerimine – liikmed saavad ise rakenduses
      registreeruda, sina saad lisada ja eemaldada. Osalustasu läheb osaleja saldole, kui võtad tasud.
    </p>

    <section v-if="isFormOpen" class="panel" aria-label="Uus üritus">
      <h2 class="panel-title">Uus üritus</h2>
      <EventForm :is-saving="isSaving" :error-message="formError" @event-save="createEvent" @event-cancel="isFormOpen = false" />
    </section>

    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>
    <p v-if="isLoading && events.length === 0" class="text-muted" role="status">Laen üritusi…</p>
    <p v-else-if="events.length === 0 && !loadError" class="card text-muted">Üritusi pole veel.{{ canEdit ? ' Loo esimene.' : '' }}</p>

    <div class="event-cards">
      <router-link v-for="event in events" :key="event.eventId" :to="{ name: 'admin-event', params: { id: event.eventId } }"
                   class="event-card">
        <span class="card-top">
          <span class="event-name">{{ event.name }}</span>
          <StatusPill v-bind="statusOf(event)" />
        </span>
        <span class="text-muted event-meta">{{ formatDate(event.startsAt) }}<template v-if="event.location"> · {{ event.location }}</template></span>
        <span v-if="event.status === 'PUBLISHED'" class="event-signup" :class="event.signupOpen ? 'text-prepaid' : 'text-muted'">
          {{ event.signupOpen ? 'Registreerimine avatud' : 'Registreerimine suletud' }}
        </span>
        <span class="figures">
          <span class="figure"><span class="text-muted">Osalejaid</span><span class="figure-value">{{ event.participantCount }}</span></span>
          <span class="figure"><span class="text-muted">Tasudest</span><span class="figure-value">{{ formatEuro(event.feeIncomeCents) }}</span></span>
          <span class="figure">
            <span class="text-muted">Tulemus</span>
            <span class="figure-value" :class="event.plannedResultCents < 0 ? 'text-debt' : 'text-prepaid'">{{ formatEuro(event.plannedResultCents) }}</span>
          </span>
        </span>
      </router-link>
    </div>
  </main>
</template>

<script>
import AdminEventService from '@/api-services/AdminEventService'
import StatusPill from '@/components/common/StatusPill.vue'
import EventForm from '@/components/forms/EventForm.vue'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { EVENT_STATUS } from '@/utils/eventFees'
import { formatDate, formatEuro } from '@/utils/format'

export default {
  name: 'AdminEventsView',
  components: { EventForm, StatusPill },
  data() {
    return {
      canEdit: canEdit('EVENTS'),
      events: [],
      isLoading: false,
      loadError: '',
      isFormOpen: false,
      isSaving: false,
      formError: ''
    }
  },
  methods: {
    load() {
      this.isLoading = true
      AdminEventService.getEvents()
        .then(response => this.events = response.data)
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    // A new event is a draft; its page has the fees, participants and budget
    createEvent(event) {
      this.isSaving = true
      this.formError = ''
      AdminEventService.createEvent(event)
        .then(response => this.$router.push({ name: 'admin-event', params: { id: response.data.eventId } }))
        .catch(error => this.formError = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isSaving = false)
    },
    statusOf(event) {
      return EVENT_STATUS[event.status]
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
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
.btn-header {
  min-height: var(--touch-min);
  font-size: 17px;
}

.intro {
  max-width: 900px;
}

.panel-title {
  margin-bottom: 14px;
  font-size: 18px;
}

.event-cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 14px;
}

.event-card {
  padding: 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
  color: var(--color-text);
  font-weight: 400;
  text-decoration: none;
}

.event-card:hover {
  color: var(--color-text);
  border-color: var(--color-line-strong);
  background: var(--color-surface-raised);
}

.card-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 10px;
}

.event-name {
  font-size: 19px;
  font-weight: 700;
}

.event-meta,
.event-signup {
  font-size: 15px;
}

.figures {
  margin-top: 8px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.figure {
  display: flex;
  flex-direction: column;
  font-size: 14px;
}

.figure-value {
  font-size: 17px;
  font-weight: 700;
}
</style>
