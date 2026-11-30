<template>
  <!-- Asks before something that cannot be undone (waiving a fee, sending invoices) -->
  <div class="modal-backdrop" @keydown.esc="$emit('event-cancel')">
    <div class="modal" role="alertdialog" aria-modal="true" aria-labelledby="confirm-title" aria-describedby="confirm-text">
      <h2 id="confirm-title">{{ title }}</h2>
      <p id="confirm-text" class="text-muted">{{ text }}</p>
      <div class="modal-buttons">
        <button ref="cancelButton" type="button" class="btn btn-secondary" @click="$emit('event-cancel')">Loobu</button>
        <button type="button" class="btn" :class="isDanger ? 'btn-danger' : 'btn-primary'" :disabled="isBusy"
                @click="$emit('event-confirm')">{{ confirmLabel }}</button>
      </div>
    </div>
  </div>
</template>

<script>
export default {
  name: 'ConfirmModal',
  props: {
    title: {
      type: String,
      required: true
    },
    text: {
      type: String,
      required: true
    },
    confirmLabel: {
      type: String,
      required: true
    },
    isDanger: {
      type: Boolean,
      default: false
    },
    // While the confirmed action runs: the button stays disabled so it cannot run twice
    isBusy: {
      type: Boolean,
      default: false
    }
  },
  emits: ['event-confirm', 'event-cancel'],
  // Focus on "Loobu": Enter must not confirm by accident
  mounted() {
    this.$refs.cancelButton.focus()
  }
}
</script>

<style scoped>
.modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 50;
  padding: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.7);
}

.modal {
  width: 100%;
  max-width: 460px;
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  border-radius: var(--radius-lg);
  border: 1px solid var(--color-line-strong);
  background: var(--color-surface);
}

.modal h2 {
  font-size: 22px;
}

.modal-buttons {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
</style>
