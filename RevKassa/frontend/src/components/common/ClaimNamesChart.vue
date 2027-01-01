<template>
  <!-- The largest settled claims by name. Every bar has its name and sum beside it; the table on the page has the rest -->
  <figure class="card chart">
    <figcaption>Suurimad tasutud nõuded (€)</figcaption>
    <p v-if="bars.length === 0" class="text-muted">Tasutud nõudeid pole.</p>
    <ol v-else class="bars">
      <li v-for="bar in bars" :key="bar.description" class="bar-row" :title="hoverText(bar)">
        <div class="bar-label">
          <span class="bar-name">{{ bar.description }}</span>
          <span class="bar-value">{{ formatEuro(bar.settledCents) }}</span>
        </div>
        <div class="bar" :style="{ width: bar.width + '%' }"></div>
      </li>
    </ol>
  </figure>
</template>

<script>
import { formatEuro, plural } from '@/utils/format'
import { chartBars, shareText } from '@/utils/monthlyIncome'

export default {
  name: 'ClaimNamesChart',
  props: {
    // [{ description, settledCount, settledCents, share }]
    claimNames: {
      type: Array,
      required: true
    }
  },
  computed: {
    bars() {
      return chartBars(this.claimNames)
    }
  },
  methods: {
    hoverText(bar) {
      return bar.description + ': ' + formatEuro(bar.settledCents) + ', ' + plural(bar.settledCount, 'nõue', 'nõuet') + ', ' + shareText(bar.share)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    }
  }
}
</script>

<style scoped>
.chart {
  margin: 0;
}

figcaption {
  margin-bottom: 12px;
  font-family: var(--font-display);
  font-size: 20px;
  font-weight: 700;
}

.bars {
  margin: 0;
  padding: 0;
  list-style: none;
}

.bar-row {
  padding: 5px 0;
}

.bar-row:hover .bar {
  background: var(--color-accent);
}

.bar-label {
  margin-bottom: 4px;
  display: flex;
  justify-content: space-between;
  gap: 12px;
  font-size: 15px;
}

.bar-name {
  min-width: 0;
  overflow-wrap: anywhere;
}

.bar-value {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

/* The smallest sum is still seen */
.bar {
  min-width: 2px;
  height: 12px;
  border-radius: 0 4px 4px 0;
  background: var(--color-primary);
}
</style>
