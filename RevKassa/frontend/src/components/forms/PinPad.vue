<template>
  <div class="pin-pad">
    <div class="pin-dots" role="status" :aria-label="pin.length + ' / ' + pinLength + ' numbrit sisestatud'">
      <span v-for="position in pinLength" :key="position" class="pin-dot"
            :class="{ 'pin-dot--filled': position <= pin.length }"></span>
    </div>

    <!-- Messages from the parent (wrong PIN, lockout) sit between the dots and the keys, as in the mockup -->
    <slot></slot>

    <div class="pin-keys">
      <button v-for="key in keys" :key="key.value" type="button" class="pin-key"
              :class="{ 'pin-key--action': key.isAction }" :aria-label="key.ariaLabel" :disabled="disabled"
              @click="pressKey(key.value)">
        {{ key.label }}
      </button>
    </div>
  </div>
</template>

<script>
const PIN_LENGTH = 6
const CLEAR = 'clear'
const BACKSPACE = 'backspace'

export default {
  name: 'PinPad',
  props: {
    // While the parent sends the PIN or the device is locked
    disabled: {
      type: Boolean,
      default: false
    }
  },
  emits: ['event-pin-entered'],
  data() {
    return {
      pin: '',
      pinLength: PIN_LENGTH,
      keys: [
        { value: '1', label: '1' }, { value: '2', label: '2' }, { value: '3', label: '3' },
        { value: '4', label: '4' }, { value: '5', label: '5' }, { value: '6', label: '6' },
        { value: '7', label: '7' }, { value: '8', label: '8' }, { value: '9', label: '9' },
        { value: CLEAR, label: 'C', ariaLabel: 'Tühjenda', isAction: true },
        { value: '0', label: '0' },
        { value: BACKSPACE, label: '⌫', ariaLabel: 'Kustuta viimane number', isAction: true }
      ]
    }
  },
  methods: {
    pressKey(value) {
      if (this.disabled) {
        return
      }
      if (value === CLEAR) {
        this.pin = ''
      } else if (value === BACKSPACE) {
        this.pin = this.pin.slice(0, -1)
      } else {
        this.addDigit(value)
      }
    },
    addDigit(digit) {
      if (this.pin.length >= PIN_LENGTH) {
        return
      }
      this.pin += digit
      if (this.pin.length === PIN_LENGTH) {
        // Cleared at once: after a wrong PIN or a lockout the next person starts from empty dots
        this.$emit('event-pin-entered', this.pin)
        this.pin = ''
      }
    },
    // The number keys of a keyboard work too: digits, Backspace, and Escape or Delete to clear
    handleKeydown(event) {
      if (event.ctrlKey || event.metaKey || event.altKey) {
        return
      }
      const value = this.keyValueFor(event.key)
      if (value !== null) {
        event.preventDefault()
        this.pressKey(value)
      }
    },
    keyValueFor(key) {
      if (/^[0-9]$/.test(key)) {
        return key
      }
      if (key === 'Backspace') {
        return BACKSPACE
      }
      return key === 'Escape' || key === 'Delete' ? CLEAR : null
    }
  },
  beforeMount() {
    window.addEventListener('keydown', this.handleKeydown)
  },
  beforeUnmount() {
    window.removeEventListener('keydown', this.handleKeydown)
  }
}
</script>

<style scoped>
.pin-pad {
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
}

.pin-dots {
  height: 28px;
  display: flex;
  align-items: center;
  gap: 14px;
}

.pin-dot {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  border: 2px solid #6A746F;
}

.pin-dot--filled {
  background: var(--color-primary);
  border-color: var(--color-accent);
}

.pin-keys {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.pin-key {
  height: 68px;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
  color: var(--color-text);
  font-size: 28px;
  font-weight: 600;
  touch-action: manipulation;
}

.pin-key:active:not(:disabled) {
  background: var(--color-surface-raised);
}

.pin-key--action {
  border-color: var(--color-line-strong);
  background: transparent;
}

.pin-key:disabled {
  opacity: 0.35;
}

@media (min-width: 1024px) {
  .pin-dots {
    gap: 18px;
  }

  .pin-keys {
    gap: 14px;
  }

  .pin-key {
    height: 76px;
  }
}
</style>
