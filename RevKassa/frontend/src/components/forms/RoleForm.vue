<template>
  <form class="role-form" novalidate @submit.prevent="save">
    <div class="role-fields">
      <label class="field">
        Nimi
        <input v-model.trim="form.name" class="input-compact" maxlength="50" placeholder="nt Tartu laekur"
               :aria-invalid="isNameInvalid || isNameTaken">
      </label>
      <label class="field">
        Linn
        <select v-model="form.cityId" class="input-compact">
          <option :value="null">Kõik linnad</option>
          <option v-for="city in selectableCities" :key="city.cityId" :value="city.cityId">
            {{ city.name }}{{ city.active ? '' : ' (mitteaktiivne)' }}
          </option>
        </select>
      </label>
    </div>

    <p class="text-muted hint">
      "Muudab" sisaldab ka vaatamist. Liikmed ja Pildikogu on kõigil linnadel ühised: ka ühe linna roll näeb seal kõike.
    </p>

    <div class="page-groups">
      <section v-for="group in groups" :key="group.key" class="page-group" :aria-labelledby="'pages-' + group.key">
        <h3 :id="'pages-' + group.key">{{ group.label }}</h3>
        <fieldset v-for="item in group.pages" :key="item.page" class="page-row">
          <legend class="visually-hidden">{{ item.label }}</legend>
          <span class="page-name" aria-hidden="true">{{ item.label }}</span>
          <span class="levels">
            <label v-for="option in levelOptions" :key="option.value" class="level"
                   :class="{ 'level--chosen': form.levels[item.page] === option.value, 'level--none': option.value === '' }">
              <input v-model="form.levels[item.page]" type="radio" class="visually-hidden" :name="'level-' + item.page"
                     :value="option.value" :aria-label="option.spoken">
              {{ option.label }}
            </label>
          </span>
        </fieldset>
      </section>
    </div>

    <p v-if="validationMessage || errorMessage" class="form-error" role="alert">{{ validationMessage || errorMessage }}</p>
    <div class="form-buttons">
      <button type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Loobu</button>
      <button type="submit" class="btn btn-primary" :disabled="isSaving">{{ role ? 'Salvesta' : 'Lisa roll' }}</button>
    </div>
  </form>
</template>

<script>
import { defaultActiveCityId } from '@/utils/adminCity'
import { ADMIN_PAGE_GROUPS, LEVEL_EDIT, LEVEL_NONE, LEVEL_VIEW, toPageLevels, toPermissions } from '@/utils/adminPages'

export default {
  name: 'RoleForm',
  props: {
    // The role being edited; null for a new one. The parent gives the form a new key for another role
    role: {
      type: Object,
      default: null
    },
    cities: {
      type: Array,
      required: true
    },
    isSaving: {
      type: Boolean,
      default: false
    },
    errorMessage: {
      type: String,
      default: ''
    },
    isNameTaken: {
      type: Boolean,
      default: false
    }
  },
  emits: ['event-save', 'event-cancel'],
  data() {
    return {
      // A new role starts with one city: "Kõik linnad" is the wider right and has to be chosen
      form: {
        name: this.role ? this.role.name : '',
        cityId: this.role ? this.role.cityId : defaultActiveCityId(this.cities),
        levels: toPageLevels(this.role ? this.role.permissions : [])
      },
      groups: ADMIN_PAGE_GROUPS,
      levelOptions: [
        { value: LEVEL_NONE, label: '–', spoken: 'Ei näe' },
        { value: LEVEL_VIEW, label: 'Vaatab', spoken: 'Vaatab' },
        { value: LEVEL_EDIT, label: 'Muudab', spoken: 'Muudab' }
      ],
      isNameInvalid: false,
      validationMessage: ''
    }
  },
  computed: {
    // Active cities, plus the role's own if it has been deactivated meanwhile
    selectableCities() {
      return this.cities.filter(city => city.active || (this.role && city.cityId === this.role.cityId))
    }
  },
  methods: {
    save() {
      const permissions = toPermissions(this.form.levels)
      this.isNameInvalid = this.form.name === ''
      this.validationMessage = this.findProblem(permissions)
      if (this.validationMessage !== '') {
        return
      }
      const request = { name: this.form.name, cityId: this.form.cityId, permissions: permissions }
      if (this.role) {
        request.version = this.role.version
      }
      this.$emit('event-save', request)
    },
    findProblem(permissions) {
      if (this.isNameInvalid) {
        return 'Sisesta rolli nimi.'
      }
      return permissions.length === 0 ? 'Vali vähemalt üks leht, mida roll vaatab või muudab.' : ''
    }
  }
}
</script>

<style scoped>
.role-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.role-fields {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
}

.role-fields .field {
  flex: 1 1 240px;
}

.role-fields .input-compact {
  width: 100%;
}

.hint {
  font-size: 14px;
}

.page-groups {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 340px), 1fr));
  gap: 14px 28px;
}

.page-group h3 {
  padding-bottom: 6px;
  border-bottom: 1px solid var(--color-line);
  color: var(--color-text-muted);
  font-size: 15px;
}

.page-row {
  min-width: 0;
  margin: 0;
  padding: 6px 0;
  border: 0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}

.page-name {
  font-weight: 600;
}

.levels {
  flex: 0 0 auto;
  display: flex;
  border: 1px solid var(--color-line-strong);
  border-radius: var(--radius-sm);
}

.level {
  position: relative;
  min-width: var(--touch-min);
  min-height: var(--touch-min);
  padding: 0 12px;
  border-radius: var(--radius-sm);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--color-text-muted);
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
}

.level--chosen {
  background: var(--color-primary);
  color: var(--color-text);
}

.level--chosen.level--none {
  background: var(--color-surface-raised);
}

.level:focus-within {
  outline: 2px solid var(--color-accent);
  outline-offset: 1px;
}

.form-buttons {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
