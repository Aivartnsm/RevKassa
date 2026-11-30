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
    <fieldset class="field field--full mandatory">
      <legend>Osalemine kohustuslik</legend>
      <p class="text-muted form-hint">
        Nende tasemete aktiivsed liikmed lisatakse avaldamisel osalejateks (tasu nende taseme järgi). Vabandatud liikme
        saad osalejate alt eemaldada.
      </p>
      <p v-if="levelsError" class="form-error">{{ levelsError }}</p>
      <div class="level-options">
        <label v-for="level in shownLevels" :key="level.levelId" class="level-option">
          <input v-model="form.mandatoryLevelIds" type="checkbox" :value="level.levelId">
          <span>{{ level.name }}<span v-if="!level.active" class="text-muted"> (peidetud)</span></span>
        </label>
      </div>
    </fieldset>
    <p v-if="!event" class="text-muted form-hint">Üritus luuakse mustandina: liikmed näevad seda alles pärast avaldamist.</p>
    <p v-if="shownError" class="form-error form-hint" role="alert">{{ shownError }}</p>
    <div class="form-buttons">
      <button type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Loobu</button>
      <button type="submit" class="btn btn-primary btn-save" :disabled="isSaving">{{ event ? 'Salvesta' : 'Loo üritus' }}</button>
    </div>
  </form>
</template>

<script>
import AdminLevelService from '@/api-services/AdminLevelService'
import { isoToTallinnLocal, tallinnLocalToIso } from '@/utils/dateRanges'
import { getErrorMessageFor } from '@/utils/errorMessages'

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
  // { name, startsAt (ISO with offset), location, description, mandatoryLevelIds }
  emits: ['event-save', 'event-cancel'],
  data() {
    return {
      form: {
        name: this.event ? this.event.name : '',
        startsAt: this.event ? isoToTallinnLocal(this.event.startsAt) : '',
        location: this.event ? this.event.location || '' : '',
        description: this.event ? this.event.description || '' : '',
        mandatoryLevelIds: this.event ? [...this.event.mandatoryLevelIds] : []
      },
      levels: [],
      levelsError: '',
      validationMessage: '',
      invalidField: ''
    }
  },
  computed: {
    // Hidden levels only when already chosen: their members may still be active
    shownLevels() {
      return this.levels.filter(level => level.active || this.form.mandatoryLevelIds.includes(level.levelId))
    },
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
        description: this.form.description === '' ? null : this.form.description,
        mandatoryLevelIds: this.form.mandatoryLevelIds
      })
    }
  },
  beforeMount() {
    AdminLevelService.getLevels()
      .then(response => this.levels = response.data)
      .catch(error => this.levelsError = 'Tasemeid ei saanud laadida: ' + getErrorMessageFor(error))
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

.mandatory {
  margin: 0;
  padding: 0;
  border: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.mandatory legend {
  padding: 0;
  font-weight: 600;
}

.level-options {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 18px;
}

.level-option {
  min-height: var(--touch-min);
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-weight: 400;
}

.level-option input {
  width: 20px;
  height: 20px;
  accent-color: var(--color-primary);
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
