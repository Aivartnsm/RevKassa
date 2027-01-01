<template>
  <span class="copy">
    <button type="button" class="btn btn-secondary" @click="copy">{{ label }}</button>
    <span role="status" :class="isFailed ? 'text-debt' : 'text-muted'">{{ message }}</span>
  </span>
</template>

<script>
import { copyText } from '@/utils/clipboard'

const MESSAGE_SHOWN_MS = 6000

export default {
  name: 'CopyButton',
  props: {
    label: {
      type: String,
      required: true
    },
    text: {
      type: String,
      required: true
    }
  },
  data() {
    return {
      message: '',
      isFailed: false,
      timerId: null
    }
  },
  methods: {
    copy() {
      copyText(this.text).then(copied => {
        this.isFailed = !copied
        this.message = copied ? 'Kopeeritud. Kleebi tabelis esimese tühja rea nime lahtrisse.' : 'Kopeerimine ei õnnestunud.'
        clearTimeout(this.timerId)
        this.timerId = setTimeout(() => this.message = '', MESSAGE_SHOWN_MS)
      })
    }
  },
  beforeUnmount() {
    clearTimeout(this.timerId)
  }
}
</script>

<style scoped>
.copy {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 14px;
}
</style>
