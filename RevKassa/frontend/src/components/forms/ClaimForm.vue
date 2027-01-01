<template>
  <!-- A new claim for one or more members, or one saved claim -->
  <form class="claim-form" novalidate @submit.prevent="save">
    <MemberPicker :members="pickableMembers" :selected-ids="form.memberIds" :single="claim !== null" :is-invalid="invalidField === 'members'"
                  @event-change="form.memberIds = $event" />
    <label class="field field--short">
      {{ form.memberIds.length > 1 ? 'Summa igaühele (€)' : 'Summa (€)' }}
      <input v-model="form.amount" class="input-compact" inputmode="text" placeholder="nt 15 või -5,50" :aria-invalid="invalidField === 'amount'">
    </label>
    <label class="field field--wide">
      Mis
      <input v-model="form.description" class="input-compact" maxlength="500" placeholder="nt Kommers" :aria-invalid="invalidField === 'description'">
    </label>
    <label class="field field--short">
      Kuupäev
      <input :value="form.claimDate" class="input-compact" type="date" min="1990-01-01" max="2100-12-31"
             :aria-invalid="invalidField === 'claimDate'" @change="changeClaimDate($event.target.value)">
    </label>
    <label class="field field--short">
      Tähtaeg
      <input v-model="form.dueDate" class="input-compact" type="date" min="1990-01-01" max="2100-12-31" :aria-invalid="invalidField === 'dueDate'">
    </label>
    <label class="field">
      Allikas
      <input v-model="form.source" class="input-compact" maxlength="100" placeholder="võib tühi olla">
    </label>
    <label class="field">
      Tehinguliik
      <input v-model="form.transactionType" class="input-compact" maxlength="100" placeholder="võib tühi olla">
    </label>
    <label class="field field--wide">
      Kommentaar
      <input v-model="form.note" class="input-compact" maxlength="500" placeholder="võib tühi olla">
    </label>
    <label v-if="cities.length > 1 && claim" class="field">
      Linn
      <select v-model="form.cityId" class="input-compact">
        <option v-for="city in cities" :key="city.cityId" :value="city.cityId">{{ city.name }}</option>
      </select>
    </label>

    <p v-if="shownError" class="form-error form-line" role="alert">{{ shownError }}</p>
    <div class="form-buttons">
      <button type="button" class="btn btn-secondary" @click="$emit('event-cancel')">{{ claim ? 'Loobu' : 'Sulge' }}</button>
      <button type="submit" class="btn btn-primary btn-save" :disabled="isSaving">{{ saveLabel }}</button>
    </div>
  </form>
</template>

<script>
import MemberPicker from '@/components/forms/MemberPicker.vue'
import { claimFormFor, claimRequest, findClaimProblem, formAfterAdding, withClaimDate } from '@/utils/claims'
import { todayInTallinn } from '@/utils/dateRanges'
import { formatEuro, parseSignedEuroInput, plural } from '@/utils/format'

export default {
  name: 'ClaimForm',
  components: { MemberPicker },
  props: {
    // The claim being changed; null for new ones
    claim: {
      type: Object,
      default: null
    },
    members: {
      type: Array,
      required: true
    },
    // Where the claim may be moved: the cities with the right to edit
    cities: {
      type: Array,
      default: () => []
    },
    isSaving: {
      type: Boolean,
      default: false
    },
    errorMessage: {
      type: String,
      default: ''
    }
  },
  // event-save: the list of new claims, or the changed claim
  emits: ['event-save', 'event-cancel'],
  data() {
    return {
      form: claimFormFor(this.claim, todayInTallinn()),
      validationMessage: '',
      invalidField: ''
    }
  },
  computed: {
    // The claim's own member can be shown even if the list of members did not load
    pickableMembers() {
      if (!this.claim || this.members.some(member => member.memberId === this.claim.memberId)) {
        return this.members
      }
      return [...this.members, { memberId: this.claim.memberId, displayName: this.claim.registerName || this.claim.memberName, active: true }]
    },
    shownError() {
      return this.validationMessage || this.errorMessage
    },
    // "Lisa 12 nõuet · 180,00 €"
    saveLabel() {
      if (this.claim) {
        return 'Salvesta'
      }
      const count = this.form.memberIds.length
      const amountCents = parseSignedEuroInput(this.form.amount)
      if (count < 2) {
        return 'Lisa nõue'
      }
      return 'Lisa ' + plural(count, 'nõue', 'nõuet') + (amountCents === null ? '' : ' · ' + formatEuro(count * amountCents))
    }
  },
  methods: {
    changeClaimDate(claimDate) {
      this.form = withClaimDate(this.form, claimDate)
    },
    save() {
      const problem = findClaimProblem(this.form)
      this.invalidField = problem ? problem.field : ''
      this.validationMessage = problem ? problem.message : ''
      if (problem) {
        return
      }
      const requests = this.form.memberIds.map(memberId => claimRequest(this.form, memberId))
      this.$emit('event-save', this.claim ? { ...requests[0], cityId: this.form.cityId, version: this.claim.version } : requests)
    },
    // Called by the page after the claims were added
    startNext() {
      this.form = formAfterAdding(this.form)
    }
  }
}
</script>

<style scoped>
.claim-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px;
}

.field {
  flex: 1 1 170px;
}

.field--short {
  flex: 0 1 180px;
}

.field--wide {
  flex: 2 1 260px;
}

.field .input-compact {
  width: 100%;
}

.form-line,
.form-buttons {
  flex: 1 1 100%;
}

.form-buttons {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.btn-save {
  min-height: var(--touch-min);
  font-size: 17px;
}

@media (max-width: 767px) {
  .field,
  .field--short,
  .field--wide {
    flex: 1 1 100%;
  }

  .form-buttons .btn {
    flex: 1 1 0;
  }
}
</style>
