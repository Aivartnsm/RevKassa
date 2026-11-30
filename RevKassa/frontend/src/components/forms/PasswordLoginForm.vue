<template>
  <form class="password-login-form" novalidate @submit.prevent="logIn">
    <label class="field">
      E-post
      <input v-model.trim="loginRequest.email" type="email" class="input" autocomplete="username" inputmode="email"
             placeholder="nimi@example.org" :disabled="isLocked">
    </label>
    <label class="field">
      Parool
      <input v-model="loginRequest.password" type="password" class="input" autocomplete="current-password"
             :disabled="isLocked">
    </label>

    <LockoutNotice v-if="isLocked" reason="Liiga palju ebaõnnestunud sisselogimisi."
                   :retry-after-seconds="lockout.retryAfterSeconds" :next-lockout-seconds="lockout.nextLockoutSeconds"
                   next-attempt-label="ebaõnnestunud katse" @event-lockout-ended="isLocked = false" />
    <p v-else-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>

    <button type="submit" class="btn btn-primary" :disabled="isSubmitting || isLocked">Logi sisse</button>
    <router-link :to="{ name: 'forgot-password' }" class="btn btn-link">Unustasid parooli?</router-link>
  </form>
</template>

<script>
import AuthService from '@/api-services/AuthService'
import LockoutNotice from '@/components/common/LockoutNotice.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatAttemptsLeft, getRetryAfterSeconds } from '@/utils/lockout'

const HTTP_TOO_MANY_REQUESTS = 429
const INVALID_DATA_IN_FIELDS = 103
const WRONG_EMAIL_OR_PASSWORD = 114

export default {
  name: 'PasswordLoginForm',
  components: { LockoutNotice },
  emits: ['event-logged-in'],
  data() {
    return {
      loginRequest: {
        email: '',
        password: ''
      },
      isSubmitting: false,
      errorMessage: '',
      isLocked: false,
      lockout: {
        retryAfterSeconds: 0,
        nextLockoutSeconds: 0
      }
    }
  },
  methods: {
    logIn() {
      if (this.loginRequest.email === '' || this.loginRequest.password === '') {
        this.errorMessage = 'Sisesta e-post ja parool.'
        return
      }
      this.isSubmitting = true
      this.errorMessage = ''
      AuthService.loginWithPassword(this.loginRequest)
        .then(response => this.$emit('event-logged-in', response.data))
        .catch(error => this.handleLoginError(error))
        .finally(() => this.isSubmitting = false)
    },
    handleLoginError(error) {
      this.loginRequest.password = ''
      if (!error.response) {
        this.errorMessage = getErrorMessageFor(error)
        return
      }
      const apiError = error.response.data || {}
      if (error.response.status === HTTP_TOO_MANY_REQUESTS) {
        this.startLockout(getRetryAfterSeconds(error), apiError.nextLockoutSeconds || 0)
        return
      }
      this.errorMessage = this.messageFor(apiError)
    },
    startLockout(retryAfterSeconds, nextLockoutSeconds) {
      this.lockout = { retryAfterSeconds: retryAfterSeconds, nextLockoutSeconds: nextLockoutSeconds }
      this.isLocked = true
    },
    // Unknown email, wrong password and a password not set yet all get the same answer from the server
    messageFor(apiError) {
      if (apiError.errorCode === WRONG_EMAIL_OR_PASSWORD && apiError.remainingAttempts) {
        return 'Vale e-post või parool. ' + formatAttemptsLeft(apiError.remainingAttempts)
      }
      if (apiError.errorCode === INVALID_DATA_IN_FIELDS) {
        return 'Kontrolli, et e-posti aadress on õige.'
      }
      return getErrorMessage(apiError.errorCode)
    }
  }
}
</script>

<style scoped>
.password-login-form {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
</style>
