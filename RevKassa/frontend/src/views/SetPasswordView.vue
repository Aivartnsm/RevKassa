<template>
  <AuthPage>
    <!-- The link is invalid: missing, unknown, expired or used. The server gives one answer for all of them. -->
    <template v-if="isLinkInvalid">
      <h1>Link ei kehti</h1>
      <div class="alert-danger" role="alert">Link on aegunud või juba kasutatud. Küsi uus link.</div>
      <router-link :to="{ name: 'forgot-password' }" class="btn btn-primary">Küsi uus link</router-link>
      <router-link :to="{ name: 'login' }" class="btn btn-secondary">Tagasi sisselogimisse</router-link>
    </template>

    <template v-else-if="isPasswordSet">
      <h1>Parool määratud</h1>
      <p class="text-muted" role="status">Nüüd saad sisse logida oma e-posti ja uue parooliga.</p>
      <router-link :to="{ name: 'login' }" class="btn btn-primary">Logi sisse</router-link>
    </template>

    <form v-else class="set-password-form" novalidate @submit.prevent="savePassword">
      <h1>Määra parool</h1>
      <p class="text-muted">
        Selle parooliga logid RevKassasse sisse oma telefonist ja arvutist. Baaritahvlis kasutad edasi PIN-koodi.
      </p>
      <label class="field">
        Uus parool
        <input v-model="password" type="password" class="input" autocomplete="new-password" aria-describedby="password-rules">
      </label>
      <PasswordRulesList id="password-rules" :password="password" />
      <label class="field">
        Uus parool uuesti
        <input v-model="passwordRepeat" type="password" class="input" autocomplete="new-password">
      </label>
      <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
      <button type="submit" class="btn btn-primary" :disabled="isSaving">Salvesta parool</button>
    </form>
  </AuthPage>
</template>

<script>
import AuthService from '@/api-services/AuthService'
import AuthPage from '@/components/common/AuthPage.vue'
import PasswordRulesList from '@/components/forms/PasswordRulesList.vue'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { isPasswordValid } from '@/utils/passwordRules'

const INVALID_DATA_IN_FIELDS = 103
const PASSWORD_LINK_INVALID = 121

export default {
  name: 'SetPasswordView',
  components: { AuthPage, PasswordRulesList },
  data() {
    return {
      token: '',
      password: '',
      passwordRepeat: '',
      isSaving: false,
      isPasswordSet: false,
      isLinkInvalid: false,
      errorMessage: ''
    }
  },
  methods: {
    savePassword() {
      this.errorMessage = this.findInputProblem()
      if (this.errorMessage !== '') {
        return
      }
      this.isSaving = true
      AuthService.setPassword(this.token, this.password)
        .then(() => this.isPasswordSet = true)
        .catch(error => this.handleSaveError(error))
        .finally(() => this.isSaving = false)
    },
    findInputProblem() {
      if (!isPasswordValid(this.password)) {
        return 'Parool ei vasta veel kõigile nõuetele.'
      }
      if (this.password !== this.passwordRepeat) {
        return 'Paroolid ei kattu.'
      }
      return ''
    },
    handleSaveError(error) {
      if (!error.response) {
        this.errorMessage = getErrorMessageFor(error)
        return
      }
      const apiError = error.response.data || {}
      if (apiError.errorCode === PASSWORD_LINK_INVALID) {
        this.isLinkInvalid = true
      } else if (apiError.errorCode === INVALID_DATA_IN_FIELDS) {
        // The server's rules are the same as ours, so this only happens if they ever drift apart
        this.errorMessage = 'Parool ei vasta nõuetele.'
      } else {
        this.errorMessage = getErrorMessage(apiError.errorCode)
      }
    },
    // The token stays in the address on purpose: phone browsers reload tabs after switching apps (e.g. to a password
    // manager), and the link must still work then. The page loads nothing from other sites, so it is not leaked.
    readTokenFromAddress() {
      const token = this.$route.query.token
      this.token = typeof token === 'string' ? token : ''
      this.isLinkInvalid = this.token === ''
    }
  },
  beforeMount() {
    this.readTokenFromAddress()
  }
}
</script>

<style scoped>
.set-password-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
</style>
