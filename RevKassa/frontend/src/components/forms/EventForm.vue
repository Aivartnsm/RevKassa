<template>
  <form class="event-form" novalidate @submit.prevent="save">
    <label class="field field--wide">
      Nimi
      <input v-model.trim="form.name" class="input-compact" maxlength="100" placeholder="nt Vastlapäev 2027"
             :aria-invalid="invalidField === 'name'">
    </label>
    <label class="field">
      Algus
      <input v-model="form.startsAt" type="datetime-local" class="input-compact" :aria-invalid="invalidField === 'startsAt'">
    </label>
    <label class="field">
      Koht
      <input v-model.trim="form.location" class="input-compact" maxlength="100" placeholder="nt klubiruum">
    </label>
    <label class="field field--full">
      Kirjeldus
      <textarea v-model.trim="form.description" class="input-compact textarea" maxlength="2000" rows="3"
                placeholder="valikuline – liikmed näevad seda"></textarea>
    </label>
    <p v-if="!event" class="text-muted form-hint">Üritus luuakse mustandina: liikmed näevad seda alles pärast avaldamist.</p>
    <p v-if="shownError" class="form-error form-hint" role="alert">{{ shownError }}</p>
    <div class="form-buttons">
      <button type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Loobu</button>
      <button type="submit" class="btn btn-primary btn-save" :disabled="isSaving">{{ event ? 'Salvesta' : 'Loo üritus' }}</button>
    </div>
  </form>
</template>

<script>
import { isoToTallinnLocal, tallinnLocalToIso } from '@/utils/dateRanges'

export default {
  name: 'EventForm',
  props: {
    // The event being edited; null for a new one
    event: {
      type: Object,
      default: null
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
  // { name, startsAt (ISO with offset), location, description }
  emits: ['event-save', 'event-cancel'],
  data() {
    return {
      form: {
        name: this.event ? this.event.name : '',
        startsAt: this.event ? isoToTallinnLocal(this.event.startsAt) : '',
        location: this.event ? this.event.location || '' : '',
        description: this.event ? this.event.description || '' : ''
      },
      validationMessage: '',
      invalidField: ''
    }
  },
  computed: {
    shownError() {
      return this.validationMessage || this.errorMessage
    }
  },
  methods: {
    save() {
      const problem = this.form.name === '' ? { field: 'name', message: 'Sisesta ürituse nimi.' }
        : this.form.startsAt === '' ? { field: 'startsAt', message: 'Vali kuupäev ja kellaaeg.' } : null
      this.invalidField = problem ? problem.field : ''
      this.validationMessage = problem ? problem.message : ''
      if (problem) {
        return
      }
      this.$emit('event-save', {
        name: this.form.name,
        startsAt: tallinnLocalToIso(this.form.startsAt),
        location: this.form.location === '' ? null : this.form.location,
        description: this.form.description === '' ? null : this.form.description
      })
    }
  }
}
</script>

<style scoped>
.event-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px;
}

.field {
  flex: 1 1 200px;
}

.field--wide {
  flex: 2 1 260px;
}

.field--full {
  flex: 1 1 100%;
}

.field .input-compact {
  width: 100%;
  color-scheme: dark;
}

.textarea {
  height: auto;
  padding: 10px 12px;
  font-family: inherit;
  resize: vertical;
}

.form-hint {
  flex: 1 1 100%;
  font-size: 14px;
}

.form-buttons {
  flex: 1 1 100%;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

@media (max-width: 767px) {
  .field,
  .field--wide {
    flex: 1 1 100%;
  }

  .form-buttons .btn {
    flex: 1 1 0;
  }
}
</style>
