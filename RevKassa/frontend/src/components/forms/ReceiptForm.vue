<template>
  <!-- A new receipt, one row of a bank statement after another, or one saved receipt -->
  <form class="receipt-form" novalidate @submit.prevent="save">
    <MemberPicker ref="picker" :members="pickableMembers" :selected-ids="form.memberIds" single :is-invalid="invalidField === 'members'"
                  @event-change="chooseMember" />
    <label class="unknown-field">
      <input type="checkbox" :checked="form.isPayerUnknown" @change="setPayerUnknown($event.target.checked)">
      <span>Maksja teadmata <span class="text-muted">– kellegi saldo ei muutu, kuni liige lisatakse</span></span>
    </label>
    <label class="field field--short">
      Summa (€)
      <input ref="amountInput" v-model="form.amount" class="input-compact" inputmode="text" placeholder="miinus = tagasimakse"
             :aria-invalid="invalidField === 'amount'">
    </label>
    <label class="field field--wide">
      Mis
      <input v-model="form.description" class="input-compact" maxlength="500" placeholder="nt makse selgitus">
    </label>
    <label class="field field--short">
      Kuupäev
      <input v-model="form.receiptDate" class="input-compact" type="date" min="1990-01-01" max="2100-12-31" :aria-invalid="invalidField === 'receiptDate'">
    </label>
    <label class="field">
      Allikas
      <select v-model="form.source" class="input-compact">
        <option value="">Määramata</option>
        <option v-for="name in sourceNames" :key="name" :value="name">{{ name }}</option>
      </select>
    </label>
    <label class="field">
      Tehinguliik
      <input v-model="form.transactionType" class="input-compact" maxlength="100" placeholder="võib tühi olla">
    </label>
    <label class="field field--wide">
      Kommentaar
      <input v-model="form.note" class="input-compact" maxlength="500" placeholder="võib tühi olla">
    </label>
    <label v-if="cities.length > 1 && receipt" class="field">
      Linn
      <select v-model="form.cityId" class="input-compact">
        <option v-for="city in cities" :key="city.cityId" :value="city.cityId">{{ city.name }}</option>
      </select>
    </label>

    <div v-if="duplicates.length > 0" class="duplicate" role="alert">
      <strong>Sama maksja sama summa on juba nimekirjas. Kas see on sama makse?</strong>
      <ul>
        <li v-for="duplicate in duplicates" :key="duplicate.receiptId">{{ describe(duplicate) }}</li>
      </ul>
      <div class="duplicate-buttons">
        <button type="button" class="btn btn-secondary" @click="$emit('event-changed')">Ära lisa</button>
        <button type="button" class="btn btn-secondary" :disabled="isSaving" @click="save({ isConfirmed: true })">Lisa ikkagi</button>
      </div>
    </div>
    <p v-if="shownError" class="form-error form-line" role="alert">{{ shownError }}</p>
    <div class="form-buttons">
      <button type="button" class="btn btn-secondary" @click="$emit('event-cancel')">{{ receipt ? 'Loobu' : 'Sulge' }}</button>
      <button type="submit" class="btn btn-primary btn-save" :disabled="isSaving">{{ receipt ? 'Salvesta' : 'Lisa laekumine' }}</button>
    </div>
  </form>
</template>

<script>
import MemberPicker from '@/components/forms/MemberPicker.vue'
import { todayInTallinn } from '@/utils/dateRanges'
import { formatDate, formatEuro } from '@/utils/format'
import { findReceiptProblem, payerName, receiptFormAfterAdding, receiptFormFor, receiptRequest, sourceNames } from '@/utils/receipts'

export default {
  name: 'ReceiptForm',
  components: { MemberPicker },
  props: {
    // The receipt being changed; null for a new one
    receipt: {
      type: Object,
      default: null
    },
    // The payer a new receipt starts with
    memberId: {
      type: Number,
      default: null
    },
    members: {
      type: Array,
      required: true
    },
    sources: {
      type: Array,
      required: true
    },
    // Where the receipt may be moved: the cities with the right to edit
    cities: {
      type: Array,
      default: () => []
    },
    // Saved receipts that may be the one being added
    duplicates: {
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
  // event-save: the request and whether a possible duplicate is accepted; event-changed: the duplicates no longer apply
  emits: ['event-save', 'event-changed', 'event-cancel'],
  data() {
    const form = receiptFormFor(this.receipt, todayInTallinn())
    return {
      form: this.memberId === null ? form : { ...form, memberIds: [this.memberId] },
      validationMessage: '',
      invalidField: ''
    }
  },
  computed: {
    // The receipt's own member can be shown even if the list of members did not load
    pickableMembers() {
      if (!this.receipt || !this.receipt.memberId || this.members.some(member => member.memberId === this.receipt.memberId)) {
        return this.members
      }
      return [...this.members, { memberId: this.receipt.memberId, displayName: payerName(this.receipt), active: true }]
    },
    sourceNames() {
      return sourceNames(this.sources, this.receipt ? this.receipt.source : '')
    },
    shownError() {
      return this.validationMessage || this.errorMessage
    }
  },
  watch: {
    form: {
      deep: true,
      handler() {
        this.$emit('event-changed')
      }
    }
  },
  methods: {
    chooseMember(memberIds) {
      this.form.memberIds = memberIds
      this.form.isPayerUnknown = false
      this.$nextTick(() => this.$refs.amountInput.focus())
    },
    setPayerUnknown(isUnknown) {
      this.form.isPayerUnknown = isUnknown
      if (isUnknown) {
        this.form.memberIds = []
      }
    },
    save({ isConfirmed = false }) {
      const problem = findReceiptProblem(this.form)
      this.invalidField = problem ? problem.field : ''
      this.validationMessage = problem ? problem.message : ''
      if (problem) {
        return
      }
      const request = receiptRequest(this.form)
      this.$emit('event-save', this.receipt ? { ...request, cityId: this.form.cityId, version: this.receipt.version } : request, isConfirmed)
    },
    // Called by the page after the receipt was added
    startNext() {
      this.form = receiptFormAfterAdding(this.form)
      this.$refs.picker.focus()
    },
    describe(receipt) {
      return [payerName(receipt), formatEuro(receipt.amountCents), formatDate(receipt.receiptDate), receipt.source, receipt.description]
        .filter(Boolean).join(' · ')
    }
  },
  mounted() {
    if (this.memberId !== null) {
      this.$refs.amountInput.focus()
    } else if (!this.receipt) {
      this.$refs.picker.focus()
    }
  }
}
</script>

<style scoped>
.receipt-form {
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

.unknown-field {
  flex: 1 1 100%;
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 10px;
}

.unknown-field input {
  width: 22px;
  height: 22px;
  flex: 0 0 auto;
  accent-color: var(--color-primary);
}

.duplicate {
  flex: 1 1 100%;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  border: 1px solid var(--color-gold);
  border-radius: var(--radius-md);
}

.duplicate ul {
  margin: 0;
  padding-left: 20px;
}

.duplicate-buttons {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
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
