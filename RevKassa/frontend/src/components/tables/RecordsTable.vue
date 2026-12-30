<template>
  <!-- The treasurer's rows (claims, receipts). Desktop: a table that sorts by its headings -->
  <div v-if="!isPhone" class="table-card">
    <table class="data-table">
      <thead>
        <tr>
          <th v-for="column in columns" :key="column.key" :class="{ num: column.isNumber }" :aria-sort="ariaSort(column)">
            <button v-if="column.sort" type="button" class="sort-button" @click="$emit('event-sort', column.sort)">
              {{ column.label }}<span aria-hidden="true" class="sort-mark">{{ sortMark(column) }}</span>
            </button>
            <template v-else>{{ column.label }}</template>
          </th>
          <th v-if="canEdit"><span class="visually-hidden">Tegevused</span></th>
        </tr>
      </thead>
      <tbody>
        <template v-for="row in rows" :key="row[idField]">
          <tr>
            <td v-for="column in columns" :key="column.key" :class="[{ num: column.isNumber }, cellClass(column.key, row)]">
              <slot name="cell" :column="column.key" :row="row" />
            </td>
            <td v-if="canEdit" class="row-actions">
              <button type="button" class="btn btn-secondary btn-small" :aria-label="'Muuda: ' + describe(row)" @click="$emit('event-edit', row)">Muuda</button>
              <button type="button" class="btn btn-secondary btn-small" :aria-label="'Kustuta: ' + describe(row)" @click="$emit('event-delete', row)">Kustuta</button>
            </td>
          </tr>
          <tr v-if="editingId === row[idField]" class="edit-row">
            <td :colspan="columns.length + 1"><slot name="edit" :row="row" /></td>
          </tr>
        </template>
      </tbody>
    </table>
  </div>

  <!-- Phone: a card per row -->
  <ul v-else class="cards">
    <li v-for="row in rows" :key="row[idField]" class="card record-card">
      <slot name="card" :row="row" />
      <slot v-if="editingId === row[idField]" name="edit" :row="row" />
      <div v-else-if="canEdit" class="card-actions">
        <button type="button" class="btn btn-secondary btn-small" :aria-label="'Muuda: ' + describe(row)" @click="$emit('event-edit', row)">Muuda</button>
        <button type="button" class="btn btn-secondary btn-small" :aria-label="'Kustuta: ' + describe(row)" @click="$emit('event-delete', row)">Kustuta</button>
      </div>
    </li>
  </ul>
</template>

<script>
const PHONE = '(max-width: 767px)'

export default {
  name: 'RecordsTable',
  props: {
    rows: {
      type: Array,
      required: true
    },
    // The field that holds a row's id
    idField: {
      type: String,
      required: true
    },
    // [{ key, label, sort, isNumber }]; no sort = the server cannot sort by it
    columns: {
      type: Array,
      required: true
    },
    sort: {
      type: String,
      default: ''
    },
    descending: {
      type: Boolean,
      default: false
    },
    canEdit: {
      type: Boolean,
      default: false
    },
    // The row whose form (slot "edit") is open under it
    editingId: {
      type: Number,
      default: null
    },
    // (column key, row) => classes of the cell
    cellClass: {
      type: Function,
      default: () => ''
    },
    // row => what the buttons of the row are about, for screen readers
    describe: {
      type: Function,
      required: true
    }
  },
  emits: ['event-sort', 'event-edit', 'event-delete'],
  data() {
    return {
      phoneQuery: window.matchMedia(PHONE),
      isPhone: window.matchMedia(PHONE).matches
    }
  },
  watch: {
    editingId() {
      this.updateIsPhone()
    }
  },
  methods: {
    ariaSort(column) {
      if (!column.sort || column.sort !== this.sort) {
        return null
      }
      return this.descending ? 'descending' : 'ascending'
    },
    sortMark(column) {
      if (!column.sort || column.sort !== this.sort) {
        return ''
      }
      return this.descending ? ' ↓' : ' ↑'
    },
    // Another layout builds the open form again and would lose what is typed (a phone turned sideways): it waits
    updateIsPhone() {
      if (this.editingId === null) {
        this.isPhone = this.phoneQuery.matches
      }
    }
  },
  beforeMount() {
    this.phoneQuery.addEventListener('change', this.updateIsPhone)
  },
  beforeUnmount() {
    this.phoneQuery.removeEventListener('change', this.updateIsPhone)
  }
}
</script>

<style scoped>
.data-table th,
.data-table td {
  padding-left: 8px;
  padding-right: 8px;
}

.data-table th.num {
  white-space: normal;
}

.sort-button {
  min-height: 32px;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
}

.sort-button:hover,
.sort-mark {
  color: var(--color-accent);
}

.row-actions {
  text-align: right;
  white-space: nowrap;
}

.row-actions .btn + .btn {
  margin-left: 6px;
}

.btn-small {
  min-height: 40px;
  padding: 0 12px;
}

.row-actions .btn-small {
  padding: 0 9px;
  font-size: 15px;
}

.edit-row td {
  background: var(--color-surface-raised);
}

.cards {
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  list-style: none;
}

.record-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  overflow-wrap: anywhere;
}

.card-actions {
  display: flex;
  gap: 8px;
}

.card-actions .btn {
  flex: 1 1 0;
}
</style>
