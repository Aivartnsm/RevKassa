<template>
  <!-- The repart's list: amounts and texts to change, rows to take out, companions to add -->
  <ul class="rows">
    <li v-for="row in rows" :key="row.key" class="row">
      <span class="who">
        <span class="name">{{ row.name }}</span>
        <span class="text-muted meta">{{ row.meta }}</span>
      </span>
      <template v-if="isEditable">
        <input class="input-compact amount" :value="row.amount" inputmode="decimal" :aria-label="'Summa eurodes: ' + row.name" :disabled="isDisabled"
               :aria-invalid="invalidFields(row).includes('amount')" @input="change(row, 'amount', $event.target.value)">
        <input class="input-compact description" :value="row.description" :maxlength="maxLength" :aria-label="'Selgitus: ' + row.name" :disabled="isDisabled"
               :aria-invalid="invalidFields(row).includes('description')" @input="change(row, 'description', $event.target.value)">
        <span class="row-buttons">
          <button type="button" class="btn-link" :aria-label="'Lisa kaaslane: ' + row.name" :disabled="isDisabled" @click="$emit('event-companion', row.key)">+ kaaslane</button>
          <button type="button" class="btn-link" :aria-label="'Eemalda: ' + row.name + ', ' + row.description" :disabled="isDisabled"
                  @click="$emit('event-change', rows.filter(other => other.key !== row.key))">Eemalda</button>
        </span>
      </template>
      <template v-else>
        <span class="amount">{{ row.amount }} €</span>
        <span class="description">{{ row.description }}</span>
      </template>
    </li>
  </ul>
</template>

<script>
import { invalidFields, MAX_ROW_DESCRIPTION_LENGTH } from '@/utils/repart'

export default {
  name: 'RepartRows',
  props: {
    // utils/repart.js
    rows: {
      type: Array,
      required: true
    },
    isEditable: {
      type: Boolean,
      required: true
    },
    isDisabled: {
      type: Boolean,
      default: false
    }
  },
  // event-change: the new rows; event-companion: the key of the member's row
  emits: ['event-change', 'event-companion'],
  data() {
    return {
      maxLength: MAX_ROW_DESCRIPTION_LENGTH
    }
  },
  methods: {
    change(row, field, value) {
      this.$emit('event-change', this.rows.map(other => other.key === row.key ? { ...row, [field]: value } : other))
    },
    invalidFields(row) {
      return invalidFields(row)
    }
  }
}
</script>

<style scoped>
.rows {
  margin: 0;
  padding: 0;
  list-style: none;
}

.row {
  min-height: var(--touch-min);
  padding: 8px 0;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 110px minmax(0, 1.2fr) auto;
  align-items: center;
  gap: 8px 12px;
  border-top: 1px solid var(--color-line);
}

.name {
  font-weight: 600;
  overflow-wrap: anywhere;
}

.meta {
  display: block;
  font-size: 14px;
}

.amount {
  width: 100%;
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.description {
  width: 100%;
  overflow-wrap: anywhere;
}

.row-buttons {
  display: flex;
  gap: 14px;
}

.btn-link {
  min-height: 32px;
  padding: 0;
  white-space: nowrap;
}

/* On a phone: the name and the amount, then the text, then the buttons */
@media (max-width: 767px) {
  .row {
    grid-template-columns: minmax(0, 1fr) 110px;
    padding: 12px 0;
  }

  .description,
  .row-buttons {
    grid-column: 1 / -1;
  }

  .row-buttons {
    justify-content: space-between;
  }

  .btn-link {
    min-height: var(--touch-min);
  }
}
</style>
