<template>
  <!-- The main numbers of a page, side by side -->
  <dl class="figures">
    <div v-for="figure in figures" :key="figure.label" class="card figure">
      <dt class="text-muted">{{ figure.label }}</dt>
      <dd :class="{ 'text-debt': figure.isDebt }">{{ figure.value }}</dd>
    </div>
  </dl>
</template>

<script>
export default {
  name: 'FigureTiles',
  props: {
    // [{ label, value, isDebt }]; isDebt = in red
    figures: {
      type: Array,
      required: true
    }
  }
}
</script>

<style scoped>
.figures {
  margin: 0;
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
}

.figure dt {
  font-size: 14px;
}

.figure dd {
  margin: 4px 0 0;
  font-family: var(--font-display);
  font-size: 28px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

@media (max-width: 767px) {
  .figures {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px;
  }

  .figure {
    padding: 12px;
  }

  .figure dd {
    font-size: 24px;
  }
}
</style>
