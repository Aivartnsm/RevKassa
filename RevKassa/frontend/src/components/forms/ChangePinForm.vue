<template>
  <form class="card change-form" novalidate @submit.prevent="save">
    <h2>Muuda PIN-koodi</h2>
    <p class="text-muted hint">Uus PIN-kood on 6 numbrit ja peab olema unikaalne. Ära kasuta sünnipäeva ega 123456.</p>
    <div class="pin-fields">
      <label class="field">
        Praegune PIN
        <input v-model="currentPin" class="input" type="password" inputmode="numeric" maxlength="6" autocomplete="off"
               :disabled="isLocked" :aria-invalid="invalidField === 'currentPin'">
      </label>
      <label class="field">
        Uus PIN
        <input v-model="newPin" class="input" type="password" inputmode="numeric" maxlength="6" autocomplete="off"
               :disabled="isLocked" :aria-invalid="invalidField === 'newPin'">
      </label>
      <label class="field">
        Uus PIN uuesti
        <input v-model="newPinRepeat" class="input" type="password" inputmode="numeric" maxlength="6" autocomplete="off"
               :disabled="isLocked" :aria-invalid="invalidField === 'newPinRepeat'">
      </label>
    </div>

    <LockoutNotice v-if="isLocked" reason="Liiga palju ebaõnnestunud katseid." :retry-after-seconds="lockout.retryAfterSeconds"
                   :next-lockout-seconds="lockout.nextLockoutSeconds" next-attempt-label="vale katse"
                   @event-lockout-ended="isLocked = false" />
    <p v-else-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>

    <div class="form-buttons">
      <button type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Loobu</button>
      <button type="submit" class="btn btn-primary" :disabled="isSaving || isLocked">Salvesta PIN</button>
    </div>
  </form>
</template>

<script>
import MeService from '@/api-services/MeService'
import LockoutNotice from '@/components/common/LockoutNotice.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatAttemptsLeft, getRetryAfterSeconds } from '@/utils/lockout'

const SIX_DIGITS = /^\d{6}$/
const HTTP_TOO_MANY_REQUESTS = 429
const WRONG_CURRENT_PIN = 143
const PIN_NOT_AVAILABLE = 144

export default {
  name: 'ChangePinForm',
  components: { LockoutNotice },
  emits: ['event-changed', 'event-cancel'],
  data() {
    return {
      currentPin: '',
      newPin: '',
      newPinRepeat: '',
      isSaving: false,
      errorMessage: '',
      invalidField: '',
      isLocked: false,
      lockout: { retryAfterSeconds: 0, nextLockoutSeconds: 0 }
    }
  },
  methods: {
    save() {
      const problem = this.findProblem()
      this.invalidField = problem ? problem.field : ''
      this.errorMessage = problem ? problem.message : ''
      if (problem) {
        return
      }
      this.isSaving = true
      MeService.changePin(this.currentPin, this.newPin)
        .then(() => this.$emit('event-changed'))
        .catch(error => this.handleError(error))
        .finally(() => this.isSaving = false)
    },
    findProblem() {
      if (!SIX_DIGITS.test(this.currentPin)) {
        return { field: 'currentPin', message: 'Praegune PIN-kood on 6 numbrit.' }
      }
      if (!SIX_DIGITS.test(this.newPin)) {
        return { field: 'newPin', message: 'Uus PIN-kood peab olema täpselt 6 numbrit.' }
      }
      if (this.newPin !== this.newPinRepeat) {
        return { field: 'newPinRepeat', message: 'Uued PIN-koodid ei kattu.' }
      }
      if (this.newPin === this.currentPin) {
        return { field: 'newPin', message: 'Uus PIN-kood peab olema eelmisest erinev.' }
      }
      return null
    },
    // The PIN fields are emptied after every failed try: nothing to copy, and the member types them again
    handleError(error) {
      this.currentPin = ''
      this.newPin = ''
      this.newPinRepeat = ''
      if (!error.response) {
        this.errorMessage = getErrorMessageFor(error)
        return
      }
      const apiError = error.response.data || {}
      if (error.response.status === HTTP_TOO_MANY_REQUESTS) {
        this.lockout = { retryAfterSeconds: getRetryAfterSeconds(error), nextLockoutSeconds: apiError.nextLockoutSeconds || 0 }
        this.isLocked = true
        return
      }
      const attempts = apiError.remainingAttempts ? ' ' + formatAttemptsLeft(apiError.remainingAttempts) : ''
      if (apiError.errorCode === WRONG_CURRENT_PIN || apiError.errorCode === PIN_NOT_AVAILABLE) {
        this.invalidField = apiError.errorCode === WRONG_CURRENT_PIN ? 'currentPin' : 'newPin'
      }
      this.errorMessage = getErrorMessage(apiError.errorCode) + attempts
    }
  }
}
</script>

<style scoped>
.change-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.change-form h2 {
  font-size: 20px;
}

.hint {
  font-size: 15px;
}

.pin-fields {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.pin-fields .input {
  width: 100%;
  letter-spacing: 4px;
}

.form-buttons {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

@media (max-width: 420px) {
  .pin-fields {
    grid-template-columns: 1fr;
  }
}
</style>
