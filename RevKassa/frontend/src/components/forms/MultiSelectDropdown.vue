<template>
  <!-- A dropdown with checkboxes. Nothing chosen means "all". -->
  <div ref="root" class="multi-select">
    <button type="button" class="input-compact toggle" :aria-expanded="isOpen" :aria-label="label + ': ' + summary"
            @click="isOpen = !isOpen">
      <span class="toggle-text">{{ summary }}</span>
      <span aria-hidden="true">▾</span>
    </button>
    <div v-if="isOpen" class="menu" role="group" :aria-label="label">
      <input v-model.trim="search" class="input-compact search" type="search" placeholder="otsi" :aria-label="'Otsi: ' + label">
      <div class="menu-tools">
        <button type="button" class="btn-link" @click="$emit('event-change', options.map(option => option.value))">Vali kõik</button>
        <button type="button" class="btn-link" @click="$emit('event-change', [])">Tühjenda</button>
      </div>
      <ul class="options">
        <li v-for="option in shownOptions" :key="option.value">
          <label class="option">
            <input type="checkbox" :checked="selected.includes(option.value)" @change="toggle(option.value)">
            <span>{{ option.label }}</span>
          </label>
        </li>
      </ul>
    </div>
  </div>
</template>

<script>
export default {
  name: 'MultiSelectDropdown',
  props: {
    label: {
      type: String,
      required: true
    },
    // [{ value, label }]
    options: {
      type: Array,
      required: true
    },
    // The chosen values; empty = all
    selected: {
      type: Array,
      required: true
    },
    allText: {
      type: String,
      default: 'Kõik'
    }
  },
  // The new list of chosen values
  emits: ['event-change'],
  data() {
    return {
      isOpen: false,
      search: ''
    }
  },
  computed: {
    shownOptions() {
      const query = this.search.toLowerCase()
      return this.options.filter(option => option.label.toLowerCase().includes(query))
    },
    summary() {
      if (this.selected.length === 0 || this.selected.length === this.options.length) {
        return this.allText
      }
      if (this.selected.length === 1) {
        const option = this.options.find(candidate => candidate.value === this.selected[0])
        return option ? option.label : '1 valitud'
      }
      return this.selected.length + ' valitud'
    }
  },
  methods: {
    toggle(value) {
      this.$emit('event-change', this.selected.includes(value)
        ? this.selected.filter(chosen => chosen !== value)
        : [...this.selected, value])
    },
    // Closes when the admin clicks or tabs anywhere outside
    closeOnOutside(event) {
      if (this.isOpen && !this.$refs.root.contains(event.target)) {
        this.isOpen = false
      }
    },
    closeOnEscape(event) {
      if (event.key === 'Escape') {
        this.isOpen = false
      }
    }
  },
  beforeMount() {
    document.addEventListener('pointerdown', this.closeOnOutside)
    document.addEventListener('focusin', this.closeOnOutside)
    document.addEventListener('keydown', this.closeOnEscape)
  },
  beforeUnmount() {
    document.removeEventListener('pointerdown', this.closeOnOutside)
    document.removeEventListener('focusin', this.closeOnOutside)
    document.removeEventListener('keydown', this.closeOnEscape)
  }
}
</script>

<style scoped>
.multi-select {
  position: relative;
}

.toggle {
  width: 100%;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  text-align: left;
  cursor: pointer;
}

.toggle-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.menu {
  position: absolute;
  z-index: 20;
  top: calc(100% + 4px);
  left: 0;
  width: max(100%, 260px);
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-line-strong);
  background: var(--color-surface-raised);
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.5);
}

.search {
  width: 100%;
}

.menu-tools {
  display: flex;
  gap: 14px;
}

.menu-tools .btn-link {
  min-height: 36px;
  padding: 0;
}

.options {
  max-height: 280px;
  overflow-y: auto;
  margin: 0;
  padding: 0;
  list-style: none;
}

.option {
  min-height: 40px;
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}

.option input {
  width: 20px;
  height: 20px;
  accent-color: var(--color-primary);
}
</style>
