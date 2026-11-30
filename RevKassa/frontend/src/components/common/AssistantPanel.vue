<template>
  <!-- Optional AI helper for the budget. Everything it says is model output: shown as plain text only ({{ }}),
       never as HTML, and nothing is added to the budget until the admin accepts a line. -->
  <aside class="card assistant" aria-labelledby="assistant-title">
    <div class="assistant-header">
      <h2 id="assistant-title">Abiline</h2>
      <span class="ai-tag">AI · valikuline</span>
    </div>
    <p class="text-muted note">
      Abiline näeb ainult ürituse andmeid: kuupäeva, kirjeldust, osalejate arvu taseme järgi ja eelarve ridu. Nimesid,
      e-posti ega saldosid ei saadeta – ära kirjuta nimesid ka ürituse kirjeldusse ega küsimusse.
    </p>

    <div class="quick-actions">
      <button v-for="action in quickActions" :key="action.kind" type="button" class="btn btn-secondary quick"
              :disabled="isAsking || !editable" @click="ask(action.kind)">{{ action.label }}</button>
    </div>
    <form class="question-form" novalidate @submit.prevent="ask('QUESTION')">
      <input v-model.trim="question" class="input-compact" maxlength="1000" aria-label="Küsimus abilisele"
             placeholder="nt mida pakkuda taimetoitlastele?" :disabled="!editable">
      <button type="submit" class="btn btn-primary btn-ask" :disabled="isAsking || !editable || question === ''">Küsi</button>
    </form>

    <p v-if="isAsking" class="text-muted" role="status">Abiline mõtleb…</p>
    <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>

    <div v-if="answer" class="answer" aria-live="polite">
      <p class="answer-text">{{ answer.answer }}</p>
      <p v-if="!answer.structured" class="text-muted small">Vastus jäi poolikuks või oli ootamatul kujul – ettepanekuid sellest ei saanud.</p>
      <ul v-if="answer.suggestedLines.length > 0" class="suggestions">
        <li v-for="(line, index) in answer.suggestedLines" :key="index" class="suggestion">
          <span class="suggestion-text">
            <span class="suggestion-description">{{ line.description }}</span>
            <span class="text-muted small">{{ categoryLabel(line.category) }} · {{ formatEuro(line.plannedCents) }}</span>
          </span>
          <span v-if="addedIndexes.includes(index)" class="text-prepaid added">Lisatud ✓</span>
          <button v-else type="button" class="btn btn-secondary btn-small" :disabled="isAdding || !editable"
                  :aria-label="'Lisa eelarvesse: ' + line.description" @click="addLine(line, index)">Lisa eelarvesse</button>
        </li>
      </ul>
    </div>

    <p class="text-muted small">
      Soovitused võivad eksida – kontrolli kogused ja hinnad üle.
      <template v-if="remainingToday !== null">Täna jäänud {{ remainingToday }} küsimust.</template>
    </p>
  </aside>
</template>

<script>
import AdminAssistantService from '@/api-services/AdminAssistantService'
import AdminEventService from '@/api-services/AdminEventService'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { BUDGET_CATEGORIES } from '@/utils/eventFees'
import { formatEuro } from '@/utils/format'

export default {
  name: 'AssistantPanel',
  props: {
    eventId: {
      type: Number,
      required: true
    },
    // A cancelled event cannot be asked about or changed (148)
    editable: {
      type: Boolean,
      default: true
    }
  },
  // The whole budget after an accepted line
  emits: ['event-budget-changed'],
  data() {
    return {
      quickActions: [
        { kind: 'BUDGET', label: 'Eelarve mustand' },
        { kind: 'QUANTITIES', label: 'Kui palju osta' },
        { kind: 'RECIPE', label: 'Retsept osalejatele' }
      ],
      question: '',
      isAsking: false,
      isAdding: false,
      answer: null,
      addedIndexes: [],
      errorMessage: '',
      remainingToday: null
    }
  },
  methods: {
    // For the quick actions the typed text goes along as an optional wish
    ask(kind) {
      this.isAsking = true
      this.errorMessage = ''
      AdminAssistantService.ask(this.eventId, kind, this.question)
        .then(response => {
          this.answer = response.data
          this.addedIndexes = []
          this.remainingToday = response.data.remainingToday
        })
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isAsking = false)
    },
    addLine(line, index) {
      this.isAdding = true
      this.errorMessage = ''
      const request = { category: line.category, description: line.description, plannedCents: line.plannedCents, actualCents: null, note: null, source: 'AI' }
      AdminEventService.addBudgetLine(this.eventId, request)
        .then(response => {
          this.addedIndexes = [...this.addedIndexes, index]
          this.$emit('event-budget-changed', response.data)
        })
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isAdding = false)
    },
    categoryLabel(category) {
      return BUDGET_CATEGORIES[category] || category
    },
    formatEuro(cents) {
      return formatEuro(cents)
    }
  }
}
</script>

<style scoped>
.assistant {
  display: flex;
  flex-direction: column;
  gap: 12px;
  border-color: var(--color-gold);
}

.assistant-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.assistant-header h2 {
  font-size: 19px;
}

.ai-tag {
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--color-gold);
  color: var(--color-gold);
  font-size: 12px;
  font-weight: 700;
}

.note,
.small {
  font-size: 13px;
}

.quick-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.quick {
  flex: 1 1 auto;
  padding: 0 12px;
  font-size: 15px;
}

.question-form {
  display: flex;
  gap: 8px;
}

.question-form .input-compact {
  flex: 1 1 auto;
  width: auto;
  min-width: 0;
}

.btn-ask {
  min-height: var(--touch-min);
  font-size: 16px;
}

.answer {
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  border-radius: var(--radius-md);
  background: var(--color-surface-raised);
}

.answer-text {
  white-space: pre-line;
}

.suggestions {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.suggestion {
  display: flex;
  align-items: center;
  gap: 10px;
}

.suggestion-text {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.suggestion-description {
  font-weight: 600;
}

.added {
  font-weight: 700;
}

.btn-small {
  min-height: 40px;
  padding: 0 12px;
}
</style>
