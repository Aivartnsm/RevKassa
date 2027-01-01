<template>
  <!-- Where the sheet's own result is not what the app calculates -->
  <div class="table-card">
    <table class="data-table">
      <thead>
        <tr>
          <th>Mis erineb</th>
          <th>Tabelis</th>
          <th>Rakenduses</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(difference, index) in differences" :key="index">
          <td>
            <span class="label">{{ labelOf(difference) }}</span>
            <span class="text-muted place">{{ placeOf(difference) }}</span>
          </td>
          <td>{{ difference.sheetValue || '–' }}</td>
          <td>{{ difference.appValue || '–' }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script>
import { differenceLabel, differencePlace } from '@/utils/sheetImport'

export default {
  name: 'SheetDifferencesTable',
  props: {
    differences: {
      type: Array,
      required: true
    }
  },
  methods: {
    labelOf(difference) {
      return differenceLabel(difference)
    },
    placeOf(difference) {
      return differencePlace(difference)
    }
  }
}
</script>

<style scoped>
.label {
  font-weight: 600;
}

.place {
  display: block;
  font-size: 14px;
  overflow-wrap: anywhere;
}
</style>
