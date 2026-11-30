<template>
  <!-- Live checklist of the password rules (utils/passwordRules.js). Neutral until something is typed. -->
  <ul class="password-rules" aria-label="Parooli nõuded">
    <li v-for="rule in visibleRules" :key="rule.id" class="password-rule"
        :class="{ 'password-rule--met': password !== '' && rule.isMet, 'password-rule--broken': password !== '' && !rule.isMet }">
      <span class="password-rule-mark" aria-hidden="true">{{ markFor(rule) }}</span>
      <span>{{ rule.label }}</span>
      <span class="visually-hidden">{{ statusFor(rule) }}</span>
    </li>
  </ul>
</template>

<script>
import { checkPasswordRules } from '@/utils/passwordRules'

export default {
  name: 'PasswordRulesList',
  props: {
    password: {
      type: String,
      required: true
    }
  },
  computed: {
    visibleRules() {
      return checkPasswordRules(this.password).filter(rule => !(rule.hiddenWhenMet && rule.isMet))
    }
  },
  methods: {
    markFor(rule) {
      if (this.password === '') {
        return '•'
      }
      return rule.isMet ? '✓' : '✗'
    },
    statusFor(rule) {
      if (this.password === '') {
        return ''
      }
      return rule.isMet ? '(täidetud)' : '(täitmata)'
    }
  }
}
</script>

<style scoped>
.password-rules {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 14px;
  color: var(--color-text-muted);
}

.password-rule {
  display: flex;
  gap: 8px;
}

.password-rule-mark {
  flex: 0 0 14px;
  font-weight: 700;
  text-align: center;
}

.password-rule--met {
  color: var(--color-accent);
}

.password-rule--broken {
  color: var(--color-error-text);
}
</style>
