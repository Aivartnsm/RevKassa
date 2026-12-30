<template>
  <!-- Where receipts come from; shared by all cities. A used source keeps its name and can only be switched off -->
  <section class="panel sources-panel" aria-labelledby="sources-title">
    <div class="sources-header">
      <h2 id="sources-title">Laekumise allikad</h2>
      <button type="button" class="btn btn-secondary btn-small" @click="$emit('event-close')">Valmis</button>
    </div>
    <p class="text-muted hint">
      Allikad on kõigil linnadel ühised. Rühm määrab, kus allikat kuu aruandes loetakse. Välja lülitatud allikat uuele
      laekumisele valida ei saa, vanad laekumised jäävad alles.
    </p>

    <ul class="source-list">
      <li v-for="source in sources" :key="source.sourceId" class="source-row" :class="{ 'source-row--off': !source.active }">
        <input v-model.trim="names[source.sourceId]" class="input-compact source-name" maxlength="100" :aria-label="'Allika nimi: ' + source.name"
               @keydown.enter.prevent="rename(source)" @blur="rename(source)">
        <select class="input-compact source-group" :value="source.reportGroup" :disabled="isBusy" :aria-label="'Rühm: ' + source.name"
                @change="update(source, { reportGroup: $event.target.value })">
          <option v-for="(label, group) in groups" :key="group" :value="group">{{ label }}</option>
        </select>
        <button type="button" class="btn btn-secondary btn-small" :aria-pressed="source.active" :disabled="isBusy"
                :aria-label="(source.active ? 'Lülita välja: ' : 'Võta kasutusele: ') + source.name"
                @click="update(source, { active: !source.active })">{{ source.active ? 'Kasutusel' : 'Väljas' }}</button>
      </li>
    </ul>

    <form class="new-source" novalidate @submit.prevent="create">
      <label class="field">
        Uus allikas
        <input v-model.trim="newSource.name" class="input-compact" maxlength="100" placeholder="nt SEB">
      </label>
      <label class="field">
        Rühm aruandes
        <select v-model="newSource.reportGroup" class="input-compact">
          <option v-for="(label, group) in groups" :key="group" :value="group">{{ label }}</option>
        </select>
      </label>
      <button type="submit" class="btn btn-secondary" :disabled="isBusy">Lisa allikas</button>
    </form>
    <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
  </section>
</template>

<script>
import AdminReceiptService from '@/api-services/AdminReceiptService'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { REPORT_GROUPS } from '@/utils/receipts'

export default {
  name: 'ReceiptSourcesPanel',
  props: {
    sources: {
      type: Array,
      required: true
    }
  },
  // After every change the page loads the sources again
  emits: ['event-changed', 'event-close'],
  data() {
    return {
      groups: REPORT_GROUPS,
      names: this.namesOf(this.sources),
      newSource: { name: '', reportGroup: 'OTHER' },
      isBusy: false,
      errorMessage: ''
    }
  },
  watch: {
    sources(sources) {
      this.names = this.namesOf(sources)
    }
  },
  methods: {
    rename(source) {
      const name = this.names[source.sourceId]
      if (this.isBusy || name === source.name) {
        return
      }
      if (name === '') {
        this.names[source.sourceId] = source.name
        return
      }
      this.update(source, { name: name })
    },
    update(source, changes) {
      this.run(AdminReceiptService.updateSource(source.sourceId,
        { name: source.name, reportGroup: source.reportGroup, active: source.active, ...changes }))
    },
    create() {
      if (this.newSource.name === '') {
        this.errorMessage = 'Sisesta allika nimi.'
        return
      }
      this.run(AdminReceiptService.createSource({ ...this.newSource, active: true })
        .then(() => this.newSource = { name: '', reportGroup: 'OTHER' }))
    },
    run(request) {
      this.isBusy = true
      this.errorMessage = ''
      request
        .catch(error => {
          this.errorMessage = getErrorMessageFor(error)
          this.names = this.namesOf(this.sources)
        })
        .finally(() => {
          this.isBusy = false
          this.$emit('event-changed')
        })
    },
    namesOf(sources) {
      return Object.fromEntries(sources.map(source => [source.sourceId, source.name]))
    }
  }
}
</script>

<style scoped>
.sources-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sources-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.sources-header h2 {
  font-size: 18px;
}

.hint {
  font-size: 14px;
}

.source-list {
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  list-style: none;
}

.source-row,
.new-source {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 8px;
}

.source-row--off .source-name {
  color: var(--color-text-muted);
}

.source-name {
  flex: 1 1 200px;
}

.source-group {
  flex: 0 1 160px;
}

.source-row .btn-small {
  min-width: 100px;
}

.new-source .field {
  flex: 1 1 180px;
}

.new-source .input-compact {
  width: 100%;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}
</style>
