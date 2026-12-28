<template>
  <form class="member-form" novalidate @submit.prevent="save">
    <label class="field field--wide">
      Nimi
      <input v-model.trim="form.displayName" class="input-compact" maxlength="100" placeholder="nt Karl Kuusk"
             :aria-invalid="invalidField === 'displayName'">
    </label>
    <label class="field field--wide">
      E-post (kohustuslik, sinna läheb parooli link)
      <input v-model.trim="form.email" class="input-compact" type="email" maxlength="254" placeholder="karl@example.org"
             :aria-invalid="invalidField === 'email'">
    </label>
    <label class="field">
      Tase
      <select v-model="form.levelId" class="input-compact">
        <option v-for="level in selectableLevels" :key="level.levelId" :value="level.levelId">
          {{ level.name }}{{ level.active ? '' : ' (peidetud)' }}
        </option>
      </select>
    </label>
    <label class="field">
      Kodulinn
      <select v-model="form.homeCityId" class="input-compact">
        <option v-for="city in selectableCities" :key="city.cityId" :value="city.cityId">
          {{ city.name }}{{ city.active ? '' : ' (mitteaktiivne)' }}
        </option>
      </select>
    </label>
    <!-- Only an admin makes someone an admin -->
    <label v-if="isAdmin" class="field">
      Roll
      <select v-model="form.role" class="input-compact">
        <option value="MEMBER">Liige</option>
        <option value="ADMIN">Admin</option>
      </select>
    </label>
    <label v-if="member" class="field">
      Olek
      <select v-model="form.active" class="input-compact">
        <option :value="true">Aktiivne</option>
        <option :value="false">Mitteaktiivne</option>
      </select>
    </label>
    <label class="checkbox-field">
      <input v-model="form.feeExempt" type="checkbox">
      Vabastatud liikmemaksust
    </label>
    <label class="checkbox-field">
      <input v-model="form.flatFeeClub" type="checkbox">
      35€ klubi
      <span class="text-muted club-hint">– klubitasu liikmemaksu asemel, üritused tasuta</span>
    </label>

    <p class="form-hint text-muted">
      <template v-if="member">Parooli määrab liige ise e-postiga saadud lingi kaudu. Admini õigused kehtivad ainult
        parooliga sisselogimisel. Mitteaktiivne liige ei saa sisse logida.</template>
      <template v-else>Luuakse unikaalne 6-kohaline PIN-kood, mida näidatakse ainult üks kord. Liige saab e-postiga lingi
        parooli määramiseks (kehtib 7 päeva). Uus liige maksab liikmemaksu alates järgmisest kuust.</template>
    </p>
    <p v-if="shownError" class="form-error form-message" role="alert">{{ shownError }}</p>

    <div class="form-buttons">
      <button v-if="canCancel" type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Loobu</button>
      <button type="submit" class="btn btn-primary btn-save" :disabled="isSaving">{{ saveLabel }}</button>
    </div>
  </form>
</template>

<script>
import { defaultActiveCityId } from '@/utils/adminCity'
import { isAdmin } from '@/utils/adminRights'

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export default {
  name: 'MemberForm',
  props: {
    // The member being edited; null for a new one
    member: {
      type: Object,
      default: null
    },
    levels: {
      type: Array,
      required: true
    },
    cities: {
      type: Array,
      required: true
    },
    saveLabel: {
      type: String,
      default: 'Salvesta'
    },
    canCancel: {
      type: Boolean,
      default: true
    },
    isSaving: {
      type: Boolean,
      default: false
    },
    errorMessage: {
      type: String,
      default: ''
    },
    // A field the server rejected, e.g. "email" when it is taken (133)
    serverInvalidField: {
      type: String,
      default: ''
    }
  },
  emits: ['event-save', 'event-cancel'],
  data() {
    return {
      isAdmin: isAdmin(),
      form: this.formFor(this.member),
      validationMessage: '',
      validationField: ''
    }
  },
  computed: {
    // Active levels, plus the member's own level if it has been hidden meanwhile
    selectableLevels() {
      return this.levels.filter(level => level.active || (this.member && level.levelId === this.member.levelId))
    },
    // Active cities, plus the member's own home city if it has been deactivated meanwhile
    selectableCities() {
      return this.cities.filter(city => city.active || (this.member && city.cityId === this.member.homeCityId))
    },
    shownError() {
      return this.validationMessage || this.errorMessage
    },
    invalidField() {
      return this.validationField || this.serverInvalidField
    }
  },
  watch: {
    member(member) {
      this.form = this.formFor(member)
      this.validationMessage = ''
      this.validationField = ''
    },
    // Levels may arrive after the form: a new member then gets the first active one
    levels() {
      if (this.form.levelId === null) {
        this.form.levelId = this.defaultLevelId()
      }
    },
    cities() {
      if (this.form.homeCityId === null) {
        this.form.homeCityId = defaultActiveCityId(this.cities)
      }
    }
  },
  methods: {
    save() {
      const problem = this.findProblem()
      this.validationField = problem ? problem.field : ''
      this.validationMessage = problem ? problem.message : ''
      if (!problem) {
        this.$emit('event-save', this.toRequest())
      }
    },
    findProblem() {
      if (this.form.displayName === '') {
        return { field: 'displayName', message: 'Sisesta nimi.' }
      }
      if (!EMAIL.test(this.form.email)) {
        return { field: 'email', message: 'Sisesta korrektne e-posti aadress: sinna saadetakse parooli link.' }
      }
      return null
    },
    toRequest() {
      const request = {
        displayName: this.form.displayName,
        email: this.form.email,
        role: this.form.role,
        feeExempt: this.form.feeExempt,
        flatFeeClub: this.form.flatFeeClub,
        levelId: this.form.levelId,
        homeCityId: this.form.homeCityId
      }
      if (this.member) {
        request.active = this.form.active
        request.version = this.member.version
      }
      return request
    },
    formFor(member) {
      if (!member) {
        return {
          displayName: '',
          email: '',
          role: 'MEMBER',
          active: true,
          feeExempt: false,
          flatFeeClub: false,
          levelId: this.defaultLevelId(),
          homeCityId: defaultActiveCityId(this.cities)
        }
      }
      return {
        displayName: member.displayName,
        email: member.email || '',
        role: member.role,
        active: member.active,
        feeExempt: member.feeExempt,
        flatFeeClub: member.flatFeeClub,
        levelId: member.levelId,
        homeCityId: member.homeCityId
      }
    },
    defaultLevelId() {
      const firstActive = this.levels.find(level => level.active)
      return firstActive ? firstActive.levelId : null
    }
  }
}
</script>

<style scoped>
.club-hint {
  font-size: 14px;
  font-weight: 400;
}

.member-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px;
}

.field {
  flex: 1 1 160px;
}

.field--wide {
  flex: 2 1 240px;
}

.field .input-compact {
  width: 100%;
}

.checkbox-field {
  flex: 1 1 200px;
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 600;
}

.checkbox-field input {
  width: 22px;
  height: 22px;
  accent-color: var(--color-primary);
}

.form-hint,
.form-message {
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
  .field--wide,
  .checkbox-field {
    flex: 1 1 100%;
  }

  .form-buttons .btn {
    flex: 1 1 0;
  }
}
</style>
