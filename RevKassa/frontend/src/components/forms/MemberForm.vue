<template>
  <form class="member-form" novalidate @submit.prevent="save">
    <label class="field field--wide">
      Nimi
      <input v-model.trim="form.displayName" class="input-compact" maxlength="100" placeholder="nt Karl Kuusk"
             :aria-invalid="invalidField === 'displayName'">
    </label>
    <label class="field field--wide">
      {{ isAdminRole ? 'E-post (adminil kohustuslik)' : 'E-post (sinna läheb parooli link)' }}
      <input v-model.trim="form.email" class="input-compact" type="email" maxlength="254" placeholder="karl@example.org"
             :aria-invalid="invalidField === 'email'" :aria-describedby="hasEmail ? null : 'no-email-hint'">
    </label>
    <p v-if="!hasEmail && !isAdminRole" id="no-email-hint" class="form-hint text-muted">
      E-post puudub: ei saa sisse logida ega kirju. Kui annad liikmele PIN-i (nupp "Uus PIN"), saab ta tahvlis siiski sisse.
    </p>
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
      <input v-model="form.flatFeeClub" type="checkbox">
      <span class="club-name">30-klubi</span>
      <span class="text-muted club-hint">– klubi liikmemaks, üritused tasuta</span>
    </label>

    <MemberTreasurerFields v-if="hasTreasurerData" :model-value="form.treasurer" :cities="cities" :saved="member && member.treasurer"
                           :starts-open="member !== null" :invalid-field="invalidField" :notice="formerNotice"
                           @update:model-value="setTreasurer" />

    <p v-if="member || hasEmail" class="form-hint text-muted">
      <template v-if="member">Parooli määrab liige ise e-postiga saadud lingi kaudu. Admini õigused kehtivad ainult
        parooliga sisselogimisel. Mitteaktiivne liige ei saa sisse logida.</template>
      <template v-else>Luuakse unikaalne 6-kohaline PIN-kood, mida näidatakse ainult üks kord. Liige saab e-postiga lingi
        parooli määramiseks (kehtib 7 päeva).</template>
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
import { findTreasurerProblem, treasurerFormFor, treasurerRequest } from '@/utils/memberTreasurer'
import MemberTreasurerFields from './MemberTreasurerFields.vue'

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export default {
  name: 'MemberForm',
  components: { MemberTreasurerFields },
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
      // The form itself switched the member to inactive, so it may also switch back
      wasMadeInactive: false,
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
    hasEmail() {
      return this.form.email !== ''
    },
    isAdminRole() {
      return this.form.role === 'ADMIN'
    },
    // Without the saved data the form would empty it
    hasTreasurerData() {
      return !this.member || Boolean(this.member.treasurer)
    },
    // Only a suggestion: the state can be switched back before saving
    formerNotice() {
      if (!this.isFormer(this.form.treasurer)) {
        return ''
      }
      if (!this.member) {
        return 'Uus liige on alguses aktiivne. Kui ta ei tohi sisse logida, muuda pärast lisamist olek mitteaktiivseks.'
      }
      return this.wasMadeInactive && !this.form.active
        ? 'Olek muudeti mitteaktiivseks: liige ei saa enam sisse logida. Kui ta käib endiselt, muuda olek tagasi.' : ''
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
      this.wasMadeInactive = false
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
    setTreasurer(treasurer) {
      const wasFormer = this.isFormer(this.form.treasurer)
      const isFormer = this.isFormer(treasurer)
      this.form.treasurer = treasurer
      if (!this.member || wasFormer === isFormer) {
        return
      }
      if (isFormer && this.form.active) {
        this.form.active = false
        this.wasMadeInactive = true
      } else if (!isFormer && this.wasMadeInactive) {
        this.form.active = true
        this.wasMadeInactive = false
      }
    },
    isFormer(treasurer) {
      return treasurer.resigned || treasurer.deceased
    },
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
      if (!this.hasEmail && this.isAdminRole) {
        return { field: 'email', message: 'Adminil peab e-post olema: muidu ei saa ta sisse logida.' }
      }
      if (this.hasEmail && !EMAIL.test(this.form.email)) {
        return { field: 'email', message: 'Sisesta korrektne e-posti aadress: sinna saadetakse parooli link.' }
      }
      return this.hasTreasurerData ? findTreasurerProblem(this.form.treasurer) : null
    },
    toRequest() {
      const request = {
        displayName: this.form.displayName,
        email: this.form.email || null,
        role: this.form.role,
        flatFeeClub: this.form.flatFeeClub,
        levelId: this.form.levelId,
        homeCityId: this.form.homeCityId
      }
      if (this.hasTreasurerData) {
        request.treasurer = treasurerRequest(this.form.treasurer)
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
          flatFeeClub: false,
          levelId: this.defaultLevelId(),
          homeCityId: defaultActiveCityId(this.cities),
          treasurer: treasurerFormFor(null)
        }
      }
      return {
        displayName: member.displayName,
        email: member.email || '',
        role: member.role,
        active: member.active,
        flatFeeClub: member.flatFeeClub,
        levelId: member.levelId,
        homeCityId: member.homeCityId,
        treasurer: treasurerFormFor(member.treasurer)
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
  flex: 1 1 280px;
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 600;
}

.club-name {
  white-space: nowrap;
}

.checkbox-field input {
  flex: 0 0 auto;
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
