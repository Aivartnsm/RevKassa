<template>
  <!-- A new PIN is shown this one time only: the server keeps no readable copy -->
  <div class="modal-backdrop">
    <div class="modal" role="dialog" aria-modal="true" aria-labelledby="new-pin-title" aria-describedby="new-pin-text">
      <h2 id="new-pin-title">Uus PIN-kood: {{ memberName }}</h2>
      <p v-if="message" class="form-success">{{ message }}</p>
      <p class="pin" :aria-label="'PIN ' + pin.split('').join(' ')">{{ pin }}</p>
      <p id="new-pin-text" class="text-muted">
        Ütle või anna see liikmele kohe. Seda näidatakse ainult üks kord – loetaval kujul seda kuskil ei hoita.
        Liige saab PIN-i hiljem ise konto lehel muuta.
      </p>
      <button ref="closeButton" type="button" class="btn btn-primary" @click="$emit('event-close')">Sain aru</button>
    </div>
  </div>
</template>

<script>
export default {
  name: 'NewPinModal',
  props: {
    memberName: {
      type: String,
      required: true
    },
    pin: {
      type: String,
      required: true
    },
    // e.g. "Kutse saadetud aadressile …" after adding a member
    message: {
      type: String,
      default: ''
    }
  },
  emits: ['event-close'],
  mounted() {
    this.$refs.closeButton.focus()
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
  max-width: 440px;
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  border-radius: var(--radius-lg);
  border: 1px solid var(--color-accent);
  background: var(--color-surface);
}

.modal h2 {
  font-size: 22px;
}

.pin {
  padding: 12px 0;
  text-align: center;
  font-family: var(--font-display);
  font-size: 56px;
  font-weight: 700;
  letter-spacing: 12px;
  color: var(--color-accent);
  font-variant-numeric: tabular-nums;
}
</style>
