<template>
  <!-- What is wrong or missing in the sheet, by kind; what stops the import is open and in red -->
  <div class="problems">
    <details v-for="group in groups" :key="group.kind" class="card problem" :class="{ 'problem--blocking': group.blocking }" :open="group.blocking">
      <summary>
        <span class="title">{{ group.title }}</span>
        <StatusPill :label="String(group.places.length)" :tone="group.blocking ? 'danger' : 'neutral'" />
        <span class="text-muted hint">{{ group.hint }}</span>
      </summary>
      <ul class="places">
        <li v-for="(place, index) in group.places" :key="index">{{ place }}</li>
      </ul>
    </details>
  </div>
</template>

<script>
import StatusPill from '@/components/common/StatusPill.vue'
import { problemGroups } from '@/utils/sheetImport'

export default {
  name: 'SheetProblems',
  components: { StatusPill },
  props: {
    problems: {
      type: Array,
      required: true
    }
  },
  computed: {
    groups() {
      return problemGroups(this.problems)
    }
  }
}
</script>

<style scoped>
.problems {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.problem {
  padding: 12px 16px;
}

.problem--blocking {
  border-color: var(--color-debt);
}

summary {
  min-height: 32px;
  cursor: pointer;
}

.title {
  margin-right: 8px;
  font-weight: 600;
}

.hint {
  display: block;
  font-size: 14px;
}

.places {
  max-height: 260px;
  margin: 10px 0 0;
  padding-left: 20px;
  overflow-y: auto;
  overflow-wrap: anywhere;
}
</style>
