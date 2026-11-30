<template>
  <form class="card change-form" novalidate @submit.prevent="save">
    <h2>Muuda parooli</h2>
    <p class="text-muted hint">Parooliga logid sisse telefonist ja arvutist.</p>
    <label class="field">
      Praegune parool
      <input v-model="currentPassword" class="input" type="password" autocomplete="current-password" :disabled="isLocked"
             :aria-invalid="invalidField === 'currentPassword'">
    </label>
    <label class="field">
      Uus parool
      <input v-model="newPassword" class="input" type="password" autocomplete="new-password" :disabled="isLocked"
             aria-describedby="new-password-rules" :aria-invalid="invalidField === 'newPassword'">
    </label>
    <PasswordRulesList id="new-password-rules" :password="newPassword" />
    <label class="field">
      Uus parool uuesti
      <input v-model="newPasswordRepeat" class="input" type="password" autocomplete="new-password" :disabled="isLocked"
             :aria-invalid="invalidField === 'newPasswordRepeat'">
    </label>

    <LockoutNotice v-if="isLocked" reason="Liiga palju valesid paroole." :retry-after-seconds="lockout.retryAfterSeconds"
                   :next-lockout-seconds="lockout.nextLockoutSeconds" next-attempt-label="vale parool"
                   @event-lockout-ended="isLocked = false" />
    <p v-else-if="errorMessage" class="form-error" role="alert">
      {{ errorMessage }}
      <template v-if="showNoPasswordHint">
        Kui sul pole veel parooli (logid sisse ainult PIN-iga), määra see lingiga
        <router-link :to="{ name: 'forgot-password' }">Unustasid parooli?</router-link>
      </template>
    </p>

    <div class="form-buttons">
      <button type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Loobu</button>
      <button type="submit" class="btn btn-primary" :disabled="isSaving || isLocked">Salvesta parool</button>
    </div>
  </form>
</template>

<script>
import MeService from '@/api-services/MeService'
import LockoutNotice from '@/components/common/LockoutNotice.vue'
import PasswordRulesList from '@/components/forms/PasswordRulesList.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatAttemptsLeft, getRetryAfterSeconds } from '@/utils/lockout'
import { isPasswordValid } from '@/utils/passwordRules'

const HTTP_TOO_MANY_REQUESTS = 429
const INVALID_DATA_IN_FIELDS = 103
const WRONG_CURRENT_PASSWORD = 124

export default {
  name: 'ChangePasswordForm',
  components: { LockoutNotice, PasswordRulesList },
  emits: ['event-changed', 'event-cancel'],
  data() {
    return {
      currentPassword: '',
      newPassword: '',
      newPasswordRepeat: '',
      isSaving: false,
      errorMessage: '',
      invalidField: '',
      showNoPasswordHint: false,
      isLocked: false,
      lockout: { retryAfterSeconds: 0, nextLockoutSeconds: 0 }
    }
  },
  methods: {
    save() {
      const problem = this.findProblem()
      this.invalidField = problem ? problem.field : ''
      this.errorMessage = problem ? problem.message : ''
      this.showNoPasswordHint = false
      if (problem) {
        return
      }
      this.isSaving = true
      MeService.changePassword(this.currentPassword, this.newPassword)
        .then(() => this.$emit('event-changed'))
        .catch(error => this.handleError(error))
        .finally(() => this.isSaving = false)
    },
    findProblem() {
      if (this.currentPassword === '') {
        return { field: 'currentPassword', message: 'Sisesta praegune parool.' }
      }
      if (!isPasswordValid(this.newPassword)) {
        return { field: 'newPassword', message: 'Uus parool ei vasta veel kõigile nõuetele.' }
      }
      if (this.newPassword !== this.newPasswordRepeat) {
        return { field: 'newPasswordRepeat', message: 'Uued paroolid ei kattu.' }
      }
      return null
    },
    handleError(error) {
      this.currentPassword = ''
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
      if (apiError.errorCode === WRONG_CURRENT_PASSWORD) {
        // A member who logs in only with a PIN has no password yet and gets this too
        this.invalidField = 'currentPassword'
        this.showNoPasswordHint = true
        const attempts = apiError.remainingAttempts ? ' ' + formatAttemptsLeft(apiError.remainingAttempts) : ''
        this.errorMessage = getErrorMessage(apiError.errorCode) + attempts
        return
      }
      if (apiError.errorCode === INVALID_DATA_IN_FIELDS && apiError.fieldErrors && apiError.fieldErrors.newPassword) {
        this.invalidField = 'newPassword'
        this.errorMessage = 'Uus parool ei vasta nõuetele.'
        return
      }
      this.errorMessage = getErrorMessage(apiError.errorCode)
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

.form-buttons {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
</style>
