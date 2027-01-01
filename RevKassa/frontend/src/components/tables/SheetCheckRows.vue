<template>
  <!-- One kind of difference from the sheet: rows to choose, and a new row's city -->
  <div class="rows">
    <p v-if="rows.length < totalCount" class="text-muted">Näha on esimesed {{ rows.length }}. Ülejäänud tulevad välja, kui need on korras ja võrdled uuesti.</p>
    <label v-if="takable.length > 0" class="check all">
      <input type="checkbox" :checked="isAllChosen" :disabled="isDisabled" @change="chooseAll($event.target.checked)">
      <span>{{ allLabel }} ({{ takable.length }})</span>
    </label>
    <div class="table-card">
      <table class="data-table">
        <thead>
          <tr>
            <th><span class="visually-hidden">Vali</span></th>
            <th>Liige</th>
            <th class="num">Summa</th>
            <th>Selgitus</th>
            <th>Kuupäev</th>
            <th>Allikas</th>
            <th>Linn</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in items" :key="item.key" class="item" :class="{ 'item--chosen': isChosen(item.key) }">
            <td class="choose-cell">
              <label class="check">
                <input type="checkbox" :checked="isChosen(item.key)" :disabled="isDisabled || !item.canTake" @change="choose([item.key], $event.target.checked)">
                <span class="visually-hidden">Vali: {{ item.cells.name.text }}, {{ item.cells.description.text }}, {{ item.cells.amount.text }}</span>
              </label>
            </td>
            <td class="name-cell">
              <span class="name">{{ item.cells.name.text }}</span>
              <span v-if="item.cells.name.old" class="old">enne: {{ item.cells.name.old }}</span>
              <span class="text-muted meta">{{ item.place }}</span>
              <span v-if="!item.canTake" class="text-debt meta">
                Rakenduses pole sellise registrinimega liiget. Lisa ta <router-link :to="{ name: 'admin-members' }">Liikmete lehel</router-link> ja võrdle uuesti.
              </span>
            </td>
            <td class="num amount-cell">{{ item.cells.amount.text }}<span v-if="item.cells.amount.old" class="old">enne: {{ item.cells.amount.old }}</span></td>
            <td class="text-cell">{{ item.cells.description.text }}<span v-if="item.cells.description.old" class="old">enne: {{ item.cells.description.old }}</span></td>
            <td class="nowrap">{{ item.cells.date.text }}<span v-if="item.cells.date.old" class="old">enne: {{ item.cells.date.old }}</span></td>
            <td>{{ item.cells.source.text }}<span v-if="item.cells.source.old" class="old">enne: {{ item.cells.source.old }}</span></td>
            <td>
              <select v-if="item.row.id === null && item.canTake" class="input-compact city" :value="cityIds[item.key] || item.row.cityId"
                      :aria-label="'Linn: ' + item.cells.name.text + ', ' + item.cells.description.text" :disabled="isDisabled"
                      @change="$emit('event-city', item.key, Number($event.target.value))">
                <option v-for="city in cities" :key="city.cityId" :value="city.cityId">{{ city.name }}</option>
              </select>
              <template v-else>{{ item.row.cityName || '–' }}</template>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <button v-if="rows.length > shownCount" type="button" class="btn btn-secondary more" @click="shownCount += pageSize">Näita veel ({{ rows.length - shownCount }})</button>
  </div>
</template>

<script>
import { canTake, rowCells, rowKey, rowPlace } from '@/utils/sheetCheck'

const PAGE_SIZE = 50

export default {
  name: 'SheetCheckRows',
  props: {
    // Of the comparison; the server sends the first 500
    rows: {
      type: Array,
      required: true
    },
    totalCount: {
      type: Number,
      required: true
    },
    allLabel: {
      type: String,
      required: true
    },
    // rowKey of each chosen row, of the other kinds too
    chosenKeys: {
      type: Array,
      required: true
    },
    // { rowKey: cityId }, only the changed ones
    cityIds: {
      type: Object,
      required: true
    },
    // The active ones
    cities: {
      type: Array,
      required: true
    },
    isDisabled: {
      type: Boolean,
      default: false
    }
  },
  // event-choose: (keys, isChosen); event-city: (key, cityId)
  emits: ['event-choose', 'event-city'],
  data() {
    return {
      pageSize: PAGE_SIZE,
      shownCount: PAGE_SIZE
    }
  },
  computed: {
    items() {
      return this.rows.slice(0, this.shownCount)
        .map(row => ({ key: rowKey(row), row: row, place: rowPlace(row), canTake: canTake(row), cells: rowCells(row) }))
    },
    takable() {
      return this.rows.filter(canTake).map(rowKey)
    },
    chosenSet() {
      return new Set(this.chosenKeys)
    },
    isAllChosen() {
      return this.takable.every(key => this.chosenSet.has(key))
    }
  },
  methods: {
    isChosen(key) {
      return this.chosenSet.has(key)
    },
    chooseAll(isChosen) {
      this.choose(this.takable, isChosen)
    },
    choose(keys, isChosen) {
      this.$emit('event-choose', keys, isChosen)
    }
  }
}
</script>

<style scoped>
.rows {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.check {
  min-width: 32px;
  min-height: 32px;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}

.check input {
  width: 20px;
  height: 20px;
  flex-shrink: 0;
  accent-color: var(--color-accent);
}

.all {
  align-self: flex-start;
  font-weight: 600;
}

.item--chosen td {
  background: var(--color-surface-raised);
}

.choose-cell {
  width: 52px;
}

.name {
  font-weight: 600;
}

.meta,
.old {
  display: block;
  font-size: 14px;
}

.old {
  color: var(--color-text-muted);
}

.name-cell,
.text-cell {
  overflow-wrap: anywhere;
}

.nowrap {
  white-space: nowrap;
}

.city {
  width: 130px;
}

.more {
  align-self: flex-start;
}

/* On a phone each row is a small card: the box, the name and the amount on the first line */
@media (max-width: 767px) {
  .data-table,
  .data-table tbody {
    display: block;
  }

  .data-table thead {
    display: none;
  }

  .item {
    padding: 12px 14px;
    display: grid;
    grid-template-columns: 44px minmax(0, 1fr) auto;
    gap: 6px 8px;
    border-bottom: 1px solid var(--color-line);
  }

  .item--chosen {
    background: var(--color-surface-raised);
  }

  .item td {
    width: auto;
    padding: 0;
    border: 0;
    grid-column: 2 / -1;
  }

  .item .choose-cell {
    grid-column: 1;
    grid-row: 1;
  }

  .item .name-cell {
    grid-column: 2;
    grid-row: 1;
  }

  .item .amount-cell {
    grid-column: 3;
    grid-row: 1;
  }

  .check {
    min-width: var(--touch-min);
    min-height: var(--touch-min);
  }
}
</style>
