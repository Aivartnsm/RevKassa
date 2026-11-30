<template>
  <AuthPage>
    <h1>Unustasid parooli?</h1>

    <div v-if="isSent" class="sent-notice" role="status">
      Kui see e-post on meil olemas, saatsime sellele lingi. Link kehtib 1 tund. Vaata ka rämpsposti kausta.
    </div>

    <form v-else class="forgot-form" novalidate @submit.prevent="sendLink">
      <p class="text-muted">Sisesta oma e-post. Saadame sellele lingi, millega saad uue parooli määrata. Link kehtib 1 tund.</p>
      <label class="field">
        E-post
        <input v-model.trim="email" type="email" class="input" autocomplete="username" inputmode="email"
               placeholder="nimi@example.org">
      </label>
      <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
      <button type="submit" class="btn btn-primary" :disabled="isSending">Saada link</button>
    </form>

    <router-link :to="{ name: 'login' }" class="btn btn-secondary">Tagasi sisselogimisse</router-link>
  </AuthPage>
</template>

<script>
import AuthService from '@/api-services/AuthService'
import AuthPage from '@/components/common/AuthPage.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'

const INVALID_DATA_IN_FIELDS = 103

export default {
  name: 'ForgotPasswordView',
  components: { AuthPage },
  data() {
    return {
      email: '',
      isSending: false,
      isSent: false,
      errorMessage: ''
    }
  },
  methods: {
    // The answer is the same whether the email exists or not, so nobody can test which addresses are members
    sendLink() {
      if (this.email === '') {
        this.errorMessage = 'Sisesta e-post.'
        return
      }
      this.isSending = true
      this.errorMessage = ''
      AuthService.requestPasswordReset(this.email)
        .then(() => this.isSent = true)
        .catch(error => this.errorMessage = this.messageFor(error))
        .finally(() => this.isSending = false)
    },
    messageFor(error) {
      if (!error.response) {
        return getErrorMessageFor(error)
      }
      const apiError = error.response.data || {}
      if (apiError.errorCode === INVALID_DATA_IN_FIELDS) {
        return 'Kontrolli, et e-posti aadress on õige.'
      }
      return getErrorMessage(apiError.errorCode)
    }
  }
}
</script>

<style scoped>
.forgot-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.sent-notice {
  padding: 16px;
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  border: 1px solid var(--color-accent);
}
</style>
