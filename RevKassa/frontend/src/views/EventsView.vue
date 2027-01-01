<template>
  <main class="events-page">
    <h1>Üritused</h1>
    <p class="text-muted intro">
      Osalustasu lisatakse sulle nõudena, kui admin tasud võtab – summa sõltub sinu liikmetasemest.
      Loobuda saab ainult admini kaudu.
    </p>

    <p v-if="isLoading && events.length === 0" class="text-muted" role="status">Laen üritusi…</p>
    <p v-else-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>
    <p v-else-if="events.length === 0" class="card text-muted">Praegu pole üritusi, kuhu registreeruda.</p>

    <div class="event-list">
      <article v-for="event in events" :key="event.eventId" class="card event-card" :aria-labelledby="'event-' + event.eventId">
        <div class="card-top">
          <h2 :id="'event-' + event.eventId">{{ event.name }}</h2>
          <StatusPill v-if="event.signedUp" label="Oled kirjas" tone="brand" />
          <StatusPill v-else-if="event.status === 'CLOSED'" label="Lõppenud" tone="neutral" />
        </div>
        <p v-if="event.mandatory" class="mandatory-note">Osalemine on sinu tasemele kohustuslik{{ event.signedUp ? '.' : ' – admin lisab sind osalejaks.' }}</p>
        <p class="text-muted meta">{{ event.cityName }} · {{ formatDate(event.startsAt) }}<template v-if="event.location"> · {{ event.location }}</template></p>
        <p v-if="event.description" class="description">{{ event.description }}</p>

        <div class="fee-row">
          <span>{{ event.signedUp ? 'Sinu tasu' : 'Sinu tasu täna' }}</span>
          <span class="fee">{{ event.feeCents === 0 ? 'tasuta' : formatEuro(event.feeCents) }}</span>
        </div>
        <p v-if="event.nextFee" class="text-muted next-fee">alates {{ formatDay(event.nextFee.validFrom) }} {{ formatEuro(event.nextFee.feeCents) }}</p>
        <p class="text-muted count">{{ plural(event.participantCount, 'osaleja', 'osalejat') }}</p>

        <template v-if="event.signedUp">
          <p class="text-muted">
            <template v-if="event.feeCents > 0">
              {{ event.charged ? 'Tasu on lisatud nõudena, vaata Konto lehelt.' : 'Tasu lisatakse nõudena, kui admin tasud võtab.' }}
            </template>
            Loobumiseks võta ühendust adminiga.
          </p>
        </template>
        <template v-else-if="canSignUp(event)">
          <p v-if="isPinSession" class="pin-hint">Registreerumiseks logi oma seadmes sisse e-posti ja parooliga.</p>
          <div v-else-if="confirmingId === event.eventId" class="confirm-box">
            <p>
              Tasu <strong>{{ event.feeCents === 0 ? '0 €' : formatEuro(event.feeCents) }}</strong> lisatakse sulle nõudena ({{ event.cityName }}),
              kui admin tasud võtab. Registreerumist saad tühistada ainult admini kaudu.
            </p>
            <div class="confirm-buttons">
              <button type="button" class="btn btn-secondary" @click="confirmingId = null">Loobu</button>
              <button type="button" class="btn btn-primary btn-signup" :disabled="isSigningUp" @click="signUp(event)">Kinnita</button>
            </div>
          </div>
          <button v-else type="button" class="btn btn-primary btn-signup" @click="confirmingId = event.eventId">Registreeru</button>
        </template>
        <p v-else-if="event.status === 'PUBLISHED'" class="text-muted">Registreerimine on suletud.</p>

        <p v-if="messageFor[event.eventId]" :class="messageFor[event.eventId].isError ? 'form-error' : 'form-success'"
           role="status">{{ messageFor[event.eventId].text }}</p>
      </article>
    </div>
  </main>
</template>

<script>
import EventService from '@/api-services/EventService'
import StatusPill from '@/components/common/StatusPill.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro, plural } from '@/utils/format'
import { getSession, LOGIN_METHOD_PASSWORD } from '@/utils/session'

const SIGNUP_CLOSED = 153
const ALREADY_SIGNED_UP = 154

export default {
  name: 'EventsView',
  components: { StatusPill },
  data() {
    return {
      events: [],
      isLoading: false,
      loadError: '',
      confirmingId: null,
      isSigningUp: false,
      // eventId → { text, isError } after a sign-up attempt
      messageFor: {}
    }
  },
  computed: {
    // On the bar tablet (PIN) members only buy: signing up needs a password login on their own device (155)
    isPinSession() {
      const session = getSession()
      return session !== null && session.loginMethod !== LOGIN_METHOD_PASSWORD
    }
  },
  methods: {
    load() {
      this.isLoading = true
      EventService.getEvents()
        .then(response => this.events = response.data)
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    canSignUp(event) {
      return event.status === 'PUBLISHED' && event.signupOpen
    },
    signUp(event) {
      this.isSigningUp = true
      EventService.signUp(event.eventId)
        .then(response => {
          this.replaceEvent(response.data)
          this.messageFor = { ...this.messageFor, [event.eventId]: { text: 'Oled kirjas!', isError: false } }
        })
        .catch(error => this.handleSignUpError(event, error))
        .finally(() => {
          this.isSigningUp = false
          this.confirmingId = null
        })
    },
    // Closed meanwhile (153) or already signed up (154, e.g. from another device): the list is loaded again
    handleSignUpError(event, error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      const text = error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
      this.messageFor = { ...this.messageFor, [event.eventId]: { text: text, isError: true } }
      if (errorCode === SIGNUP_CLOSED || errorCode === ALREADY_SIGNED_UP) {
        this.load()
      }
    },
    replaceEvent(updated) {
      this.events = this.events.map(event => (event.eventId === updated.eventId ? updated : event))
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    },
    // "01.12"
    formatDay(day) {
      return formatDate(day).slice(0, 5)
    },
    formatEuro(cents) {
      return formatEuro(cents)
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
.events-page {
  max-width: 760px;
  margin: 0 auto;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

h1 {
  font-size: 30px;
}

.intro {
  font-size: 15px;
}

.event-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.event-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.card-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 10px;
}

.card-top h2 {
  font-size: 22px;
}

.meta {
  font-size: 15px;
}

.mandatory-note {
  font-weight: 600;
  color: var(--color-gold);
}

.description {
  white-space: pre-line;
}

.fee-row {
  padding: 10px 12px;
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  border-radius: var(--radius-md);
  background: var(--color-surface-raised);
}

.fee {
  font-family: var(--font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--color-accent);
}

.next-fee,
.count {
  font-size: 14px;
}

.pin-hint {
  padding: 12px;
  border-radius: var(--radius-md);
  border: 1px dashed var(--color-line-strong);
}

.confirm-box {
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-accent);
}

.confirm-buttons {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.btn-signup {
  min-height: 52px;
  font-size: 18px;
}

@media (min-width: 1024px) {
  .events-page {
    padding: 20px 24px;
  }

  h1 {
    font-size: 36px;
  }
}
</style>
