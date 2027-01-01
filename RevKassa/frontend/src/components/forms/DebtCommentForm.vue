<template>
  <!-- The treasurer's agreement with the member and comment; both are the same in every city -->
  <form class="comment-form" @submit.prevent="save">
    <label class="field">
      Kokkulepe
      <textarea ref="agreementInput" v-model="form.agreement" class="input-compact" rows="2" maxlength="1000" placeholder="nt maksab osade kaupa"></textarea>
    </label>
    <label class="field">
      Laekuri kommentaar
      <textarea v-model="form.comment" class="input-compact" rows="2" maxlength="1000"></textarea>
    </label>
    <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
    <div class="form-buttons">
      <button type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Loobu</button>
      <button type="submit" class="btn btn-primary btn-save" :disabled="isSaving">Salvesta</button>
    </div>
  </form>
</template>

<script>
export default {
  name: 'DebtCommentForm',
  props: {
    // The member as in the list of debts, with agreement, comment and version
    debt: {
      type: Object,
      required: true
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
  emits: ['event-save', 'event-cancel'],
  data() {
    return {
      form: {
        agreement: this.debt.agreement || '',
        comment: this.debt.comment || ''
      }
    }
  },
  methods: {
    save() {
      this.$emit('event-save', {
        agreement: this.form.agreement.trim() || null,
        comment: this.form.comment.trim() || null,
        version: this.debt.version
      })
    }
  },
  mounted() {
    this.$refs.agreementInput.focus()
  }
}
</script>

<style scoped>
.comment-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.field .input-compact {
  width: 100%;
  height: auto;
  padding-top: 10px;
  padding-bottom: 10px;
  resize: vertical;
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
</style>
