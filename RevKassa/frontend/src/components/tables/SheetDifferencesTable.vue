<template>
  <!-- What is not the same in the sheet and in the app -->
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
        <tr v-for="(row, index) in rows" :key="index">
          <td>
            <span class="label">{{ row.label }}</span>
            <span class="text-muted place">{{ row.place }}</span>
          </td>
          <td>{{ row.sheet || '–' }}</td>
          <td>{{ row.app || '–' }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script>
export default {
  name: 'SheetDifferencesTable',
  props: {
    // [{ label, place, sheet, app }], all texts
    rows: {
      type: Array,
      required: true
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
