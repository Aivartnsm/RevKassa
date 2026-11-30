<template>
  <!-- Shown while the server refuses logins (429). The server counts the lockout; this only counts down. -->
  <div class="alert-danger lockout-notice" role="alert">
    <strong>{{ reason }} Proovi uuesti {{ timeLeftText }} pärast.</strong>
    <span v-if="nextLockoutSeconds > 0" class="lockout-next">Järgmine {{ nextAttemptLabel }} lukustab {{ nextLockoutText }}.</span>
  </div>
</template>

<script>
import { formatLockDuration, formatTimeLeft } from '@/utils/lockout'

const MILLIS_IN_SECOND = 1000

export default {
  name: 'LockoutNotice',
  props: {
    // e.g. "Liiga palju valesid PIN-koode."
    reason: {
      type: String,
      required: true
    },
    // From the Retry-After header
    retryAfterSeconds: {
      type: Number,
      required: true
    },
    nextLockoutSeconds: {
      type: Number,
      default: 0
    },
    // e.g. "vale PIN" → "Järgmine vale PIN lukustab 5 minutiks."
    nextAttemptLabel: {
      type: String,
      required: true
    }
  },
  emits: ['event-lockout-ended'],
  data() {
    return {
      lockedUntil: 0,
      now: Date.now(),
      timerId: null
    }
  },
  computed: {
    secondsLeft() {
      return Math.max(0, Math.ceil((this.lockedUntil - this.now) / MILLIS_IN_SECOND))
    },
    timeLeftText() {
      return formatTimeLeft(this.secondsLeft)
    },
    nextLockoutText() {
      return formatLockDuration(this.nextLockoutSeconds)
    }
  },
  methods: {
    // Compared with the clock, not counted down per tick, so a sleeping tablet still shows the right time
    tick() {
      this.now = Date.now()
      if (this.secondsLeft === 0) {
        this.stopTimer()
        this.$emit('event-lockout-ended')
      }
    },
    stopTimer() {
      clearInterval(this.timerId)
      this.timerId = null
    }
  },
  beforeMount() {
    this.lockedUntil = this.now + this.retryAfterSeconds * MILLIS_IN_SECOND
    this.timerId = setInterval(this.tick, MILLIS_IN_SECOND)
  },
  beforeUnmount() {
    this.stopTimer()
  }
}
</script>

<style scoped>
.lockout-notice {
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  text-align: center;
  font-size: 16px;
}

.lockout-next {
  color: var(--color-text-muted);
  font-size: 14px;
}
</style>
