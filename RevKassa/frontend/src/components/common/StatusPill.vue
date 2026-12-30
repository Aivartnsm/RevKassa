<template>
  <span class="status-pill" :class="'status-pill--' + tone">{{ label }}</span>
</template>

<script>
export default {
  name: 'StatusPill',
  props: {
    label: {
      type: String,
      required: true
    },
    // neutral, muted, brand (green), warning (gold), danger
    tone: {
      type: String,
      default: 'neutral',
      validator: value => ['neutral', 'muted', 'brand', 'warning', 'danger'].includes(value)
    }
  }
}
</script>

<style scoped>
.status-pill {
  display: inline-block;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 13px;
  font-weight: 700;
  white-space: nowrap;
}

.status-pill--neutral {
  background: var(--color-surface-raised);
  color: #D5DDD9;
}

.status-pill--muted {
  background: var(--color-surface-raised);
  color: var(--color-text-muted);
}

.status-pill--brand {
  background: var(--color-primary);
  color: var(--color-text);
}

.status-pill--warning {
  background: var(--color-gold);
  color: #1E1604;
}

.status-pill--danger {
  background: var(--color-debt);
  color: #2A1208;
}
</style>
