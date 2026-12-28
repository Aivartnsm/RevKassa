<template>
  <!-- The event's fee table: a row per level, a column per price period ("Algusest", "Alates 01.12") -->
  <section class="card fees" aria-labelledby="fees-title">
    <h2 id="fees-title">Osalustasu taseme järgi</h2>
    <p class="text-muted hint">
      Tasu sõltub liikmetasemest ja liitumise päevast. Juba lisatud osalejad jäävad oma tasu juurde; üksiku osaleja tasu
      saab muuta osalejate all.
    </p>

    <div class="table-card">
      <table class="data-table">
        <thead>
          <tr>
            <th>Tase</th>
            <th v-for="(period, index) in periods" :key="period.key">
              <span class="period-head">
                <span v-if="period.validFrom === null">Algusest</span>
                <input v-else v-model="period.validFrom" type="date" class="input-compact date-input"
                       :aria-label="'Perioodi algus ' + (index + 1)" :disabled="!editable">
                <button v-if="editable" type="button" class="btn-link remove-period" :aria-label="'Eemalda periood ' + (index + 1)"
                        @click="removePeriod(index)">×</button>
              </span>
            </th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="level in levels" :key="level.levelId">
            <td class="level-name">
              {{ level.levelName }}<span v-if="!level.levelActive" class="text-muted"> (peidetud)</span>
            </td>
            <td v-for="period in periods" :key="period.key">
              <input v-model="period.amounts[level.levelId]" class="input-compact amount-input" inputmode="decimal" placeholder="0,00"
                     :aria-label="level.levelName + ', ' + periodLabel(period)" :disabled="!editable"
                     :aria-invalid="invalidKeys.includes(period.key + '-' + level.levelId)">
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="periods.length === 0" class="text-muted">Perioode pole: üritus on kõigile tasuta.</p>

    <div v-if="editable" class="fees-actions">
      <button type="button" class="btn btn-secondary" :disabled="periods.length >= maxPeriods" @click="addPeriod">Lisa hinnaperiood</button>
      <button type="button" class="btn btn-primary btn-save" :disabled="isSaving" @click="save">Salvesta tasud</button>
    </div>
    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <div v-if="isConflict" class="alert-danger conflict" role="alert">
      <span>Keegi muutis üritust vahepeal. Laadi uuesti ja tee muudatus siis.</span>
      <button type="button" class="btn btn-secondary" @click="$emit('event-reload')">Laadi uuesti</button>
    </div>
    <p v-else-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
  </section>
</template>

<script>
import AdminEventService from '@/api-services/AdminEventService'
import { addDaysToDay, todayInTallinn } from '@/utils/dateRanges'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { centsToEuroInput, formatDate, parseEuroInput } from '@/utils/format'

const HTTP_CONFLICT = 409
const MAX_PERIODS = 10
const MAX_FEE_CENTS = 1000000

export default {
  name: 'EventFeesTable',
  props: {
    event: {
      type: Object,
      required: true
    },
    canEdit: {
      type: Boolean,
      default: true
    }
  },
  // event-saved: the event after saving (new version); event-reload: after a conflict
  emits: ['event-saved', 'event-reload'],
  data() {
    return {
      periods: this.periodsOf(this.event),
      maxPeriods: MAX_PERIODS,
      isSaving: false,
      errorMessage: '',
      successMessage: '',
      isConflict: false,
      invalidKeys: [],
      nextKey: 1000
    }
  },
  computed: {
    editable() {
      return this.canEdit && this.event.editable
    },
    // The same levels are in every period
    levels() {
      return this.event.feePeriods.length > 0 ? this.event.feePeriods[0].fees : []
    }
  },
  watch: {
    event(event) {
      this.periods = this.periodsOf(event)
    }
  },
  methods: {
    // A dated period, a week after the last one (or from today); the admin picks the real date
    addPeriod() {
      const lastDate = this.periods.map(period => period.validFrom).filter(day => day !== null).sort().pop()
      const validFrom = lastDate ? addDaysToDay(lastDate, 7) : todayInTallinn()
      const amounts = Object.fromEntries(this.levels.map(level => [level.levelId, '']))
      this.periods.push({ key: this.nextKey++, validFrom: validFrom, amounts: amounts })
      this.successMessage = ''
    },
    removePeriod(index) {
      this.periods.splice(index, 1)
      this.successMessage = ''
    },
    save() {
      this.clearMessages()
      const problem = this.findProblem()
      if (problem) {
        this.errorMessage = problem
        return
      }
      this.isSaving = true
      AdminEventService.updateFees(this.event.eventId, { periods: this.toRequestPeriods(), version: this.event.version })
        .then(response => {
          this.successMessage = 'Tasud salvestatud.'
          this.$emit('event-saved', response.data)
        })
        .catch(error => this.handleError(error))
        .finally(() => this.isSaving = false)
    },
    periodLabel(period) {
      return period.validFrom === null ? 'algusest' : 'alates ' + formatDate(period.validFrom)
    },
    findProblem() {
      this.invalidKeys = this.periods.flatMap(period => this.levels
        .filter(level => !this.isValidAmount(period.amounts[level.levelId]))
        .map(level => period.key + '-' + level.levelId))
      if (this.invalidKeys.length > 0) {
        return 'Kontrolli märgitud summasid: eurodes, nt 25,00 (tühi = tasuta).'
      }
      if (this.periods.some(period => period.validFrom === '')) {
        return 'Igal hinnaperioodil peab olema alguskuupäev.'
      }
      const starts = this.periods.map(period => period.validFrom)
      return new Set(starts).size !== starts.length ? 'Kaks perioodi algavad samal päeval.' : ''
    },
    isValidAmount(text) {
      if (text === undefined || String(text).trim() === '') {
        return true
      }
      const cents = parseEuroInput(text)
      return cents !== null && cents <= MAX_FEE_CENTS
    },
    toRequestPeriods() {
      return this.periods.map(period => ({
        validFrom: period.validFrom,
        fees: this.levels.map(level => {
          const text = period.amounts[level.levelId]
          return { levelId: level.levelId, amountCents: text === undefined || String(text).trim() === '' ? 0 : parseEuroInput(text) }
        })
      }))
    },
    periodsOf(event) {
      return event.feePeriods.map((period, index) => ({
        key: index,
        validFrom: period.validFrom,
        amounts: Object.fromEntries(period.fees.map(fee => [fee.levelId, fee.amountCents === 0 ? '' : centsToEuroInput(fee.amountCents)]))
      }))
    },
    clearMessages() {
      this.errorMessage = ''
      this.successMessage = ''
      this.isConflict = false
    },
    handleError(error) {
      if (error.response && error.response.status === HTTP_CONFLICT) {
        this.isConflict = true
        return
      }
      this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error)
    }
  }
}
</script>

<style scoped>
.fees {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.fees h2 {
  font-size: 19px;
}

.hint {
  font-size: 14px;
}

.period-head {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.date-input {
  width: 150px;
  color-scheme: dark;
}

.remove-period {
  min-height: 32px;
  padding: 0 6px;
  font-size: 18px;
  text-decoration: none;
  color: var(--color-text-muted);
}

.level-name {
  font-weight: 600;
  white-space: nowrap;
}

.amount-input {
  width: 110px;
}

.fees-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 10px;
}

.btn-save {
  min-height: var(--touch-min);
  font-size: 17px;
}

.conflict {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
</style>
