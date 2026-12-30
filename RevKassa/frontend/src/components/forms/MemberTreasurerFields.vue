<template>
  <!-- What the treasurer's rules need to know about a member; part of MemberForm, saved with it -->
  <details class="treasurer" :open="isOpen" @toggle="isOpen = $event.target.open">
    <summary>Laekur</summary>
    <div class="treasurer-fields">
      <label class="field field--wide">
        Nimi registris
        <input :value="modelValue.registerName" class="input-compact" maxlength="100" placeholder="Perenimi, Eesnimi"
               :aria-invalid="invalidField === 'registerName'" @input="update({ registerName: $event.target.value })">
      </label>
      <label class="field">
        Üksus
        <select :value="modelValue.mainUnit || ''" class="input-compact" @change="update({ mainUnit: $event.target.value || null })">
          <option value="">Määramata</option>
          <option v-for="(label, unit) in unitLabels" :key="unit" :value="unit">{{ label }}</option>
        </select>
      </label>
      <label v-for="cityField in cityFields" :key="cityField.name" class="field">
        {{ cityField.label }}
        <select :value="modelValue[cityField.name] || ''" class="input-compact"
                @change="update({ [cityField.name]: Number($event.target.value) || null })">
          <option value="">Määramata</option>
          <option v-for="city in citiesFor(cityField.name)" :key="city.cityId" :value="city.cityId">
            {{ city.name }}{{ city.active ? '' : ' (mitteaktiivne)' }}
          </option>
        </select>
      </label>

      <div class="field-row">
        <label class="checkbox-field">
          <input :checked="modelValue.resigned" type="checkbox" @change="update({ resigned: $event.target.checked })">
          Välja arvatud
        </label>
        <label v-if="modelValue.resigned" class="field">
          Kuupäev (tühi = teadmata)
          <input :value="modelValue.resignedOn" class="input-compact" type="date" min="1900-01-01" max="2100-12-31"
                 :aria-invalid="invalidField === 'resignedOn'" @input="update({ resignedOn: $event.target.value })">
        </label>
        <label class="checkbox-field">
          <input :checked="modelValue.deceased" type="checkbox" @change="update({ deceased: $event.target.checked })">
          Surnud
        </label>
        <label class="checkbox-field">
          <input :checked="modelValue.disciplined" type="checkbox" @change="update({ disciplined: $event.target.checked })">
          Juhtsitud
        </label>
      </div>
      <p v-if="notice" class="notice" role="status">{{ notice }}</p>

      <div v-for="exemption in exemptions" :key="exemption.kind" class="exemption">
        <label class="field">
          {{ exemption.label }}
          <select :value="modelValue[exemption.kind]" class="input-compact" @change="update({ [exemption.kind]: $event.target.value })">
            <option v-for="option in exemptionOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
        </label>
        <label v-if="modelValue[exemption.kind] === 'UNTIL'" class="field">
          Viimane päev
          <input :value="modelValue[exemption.date]" class="input-compact" type="date" min="1900-01-01" max="2100-12-31"
                 :aria-label="exemption.label + ': viimane päev'" :aria-invalid="invalidField === exemption.date"
                 @input="update({ [exemption.date]: $event.target.value })">
        </label>
      </div>

      <label class="field field--wide">
        Kokkulepe
        <textarea :value="modelValue.agreement" class="input-compact" rows="2" maxlength="1000" placeholder="nt maksab osade kaupa"
                  @input="update({ agreement: $event.target.value })"></textarea>
      </label>
      <label class="field field--wide">
        Laekuri kommentaar
        <textarea :value="modelValue.comment" class="input-compact" rows="2" maxlength="1000"
                  @input="update({ comment: $event.target.value })"></textarea>
      </label>
    </div>
  </details>
</template>

<script>
import { EXEMPTION_OPTIONS, MAIN_UNIT_LABELS } from '@/utils/memberTreasurer'

export default {
  name: 'MemberTreasurerFields',
  props: {
    // The form from treasurerFormFor
    modelValue: {
      type: Object,
      required: true
    },
    cities: {
      type: Array,
      required: true
    },
    // The member's saved data: a deactivated city stays selectable for who already has it
    saved: {
      type: Object,
      default: null
    },
    startsOpen: {
      type: Boolean,
      default: false
    },
    invalidField: {
      type: String,
      default: ''
    },
    notice: {
      type: String,
      default: ''
    }
  },
  emits: ['update:modelValue'],
  data() {
    return {
      isOpen: this.startsOpen,
      exemptionOptions: EXEMPTION_OPTIONS,
      unitLabels: MAIN_UNIT_LABELS,
      cityFields: [
        { name: 'conventCityId', label: 'Konvent' },
        { name: 'residenceCityId', label: 'Elukoht' }
      ],
      exemptions: [
        { kind: 'duesExemption', date: 'duesExemptUntil', label: 'Liikmemaksu vabastus' },
        { kind: 'repartExemption', date: 'repartExemptUntil', label: 'Reparti vabastus' }
      ]
    }
  },
  watch: {
    // A mistake must not stay hidden in the folded group
    invalidField(field) {
      if (field in this.modelValue) {
        this.isOpen = true
      }
    }
  },
  methods: {
    update(changes) {
      this.$emit('update:modelValue', { ...this.modelValue, ...changes })
    },
    citiesFor(field) {
      return this.cities.filter(city => city.active || (this.saved && city.cityId === this.saved[field]))
    }
  }
}
</script>

<style scoped>
.treasurer {
  flex: 1 1 100%;
  min-width: 0;
  padding-top: 6px;
  border-top: 1px solid var(--color-line);
}

.treasurer summary {
  min-height: var(--touch-min);
  display: list-item;
  line-height: var(--touch-min);
  font-size: 17px;
  font-weight: 700;
  cursor: pointer;
}

.treasurer-fields,
.field-row,
.exemption {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px;
}

.field-row {
  flex: 1 1 100%;
}

.exemption {
  flex: 1 1 300px;
}

.field {
  flex: 1 1 160px;
}

.field--wide {
  flex: 2 1 300px;
}

.field .input-compact {
  width: 100%;
}

textarea.input-compact {
  padding-top: 10px;
  padding-bottom: 10px;
  resize: vertical;
}

.checkbox-field {
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 10px;
  margin-right: 10px;
  font-weight: 600;
}

.checkbox-field input {
  width: 22px;
  height: 22px;
  accent-color: var(--color-primary);
}

.notice {
  flex: 1 1 100%;
  font-size: 14px;
}

@media (max-width: 767px) {
  .field,
  .field--wide,
  .checkbox-field,
  .exemption {
    flex: 1 1 100%;
  }
}
</style>
