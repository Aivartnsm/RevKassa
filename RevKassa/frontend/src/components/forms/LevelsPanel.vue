<template>
  <!-- Membership levels: they set the monthly fee and the event fees. A level in use can only be hidden. -->
  <section class="panel levels-panel" aria-labelledby="levels-title">
    <div class="levels-header">
      <h2 id="levels-title">Liikmetasemed</h2>
      <button type="button" class="btn btn-secondary btn-small" @click="$emit('event-close')">Valmis</button>
    </div>
    <p class="text-muted hint">
      Tasemed määravad ürituste osalustasu ja selle, kes maksab liikmemaksu. Kasutusel olevat taset ei saa kustutada, ainult peita – selle
      liikmed jäävad tasemele alles. Repart: kui suure osa tasemega liige maksab.
    </p>

    <ol class="level-list">
      <li v-for="(level, index) in levels" :key="level.levelId" class="level-row" :class="{ 'level-row--hidden': !level.active }">
        <span class="level-position text-muted">{{ index + 1 }}.</span>
        <input v-model.trim="names[level.levelId]" class="input-compact level-name" maxlength="50"
               :aria-label="'Taseme nimi: ' + level.name" @keydown.enter.prevent="rename(level)" @blur="rename(level)">
        <span class="text-muted level-count">{{ plural(level.memberCount, 'liige', 'liiget') }}</span>
        <button type="button" class="icon-button" :disabled="isBusy || index === 0" :aria-label="'Liiguta üles: ' + level.name"
                @click="move(index, -1)">↑</button>
        <button type="button" class="icon-button" :disabled="isBusy || index === levels.length - 1"
                :aria-label="'Liiguta alla: ' + level.name" @click="move(index, 1)">↓</button>
        <button type="button" class="state-toggle" :class="{ 'state-toggle--on': level.active }" :aria-pressed="level.active"
                :disabled="isBusy" :aria-label="(level.active ? 'Peida tase: ' : 'Võta kasutusele: ') + level.name"
                @click="toggleActive(level)">{{ level.active ? 'Kasutusel' : 'Peidetud' }}</button>
        <button v-if="level.deletable" type="button" class="btn-link delete-link" :disabled="isBusy"
                :aria-label="'Kustuta tase: ' + level.name" @click="remove(level)">Kustuta</button>
        <div class="level-rules">
          <label class="dues-field">
            <input type="checkbox" :checked="level.treasurer.paysDues" :disabled="isBusy" :aria-label="'Maksab liikmemaksu: ' + level.name"
                   @change="saveRules(level, { paysDues: $event.target.checked })">
            Maksab liikmemaksu
          </label>
          <label class="repart-field">
            Reparti osa
            <select class="input-compact" :value="level.treasurer.repartPercent || ''" :disabled="isBusy"
                    :aria-label="'Reparti osa: ' + level.name"
                    @change="saveRules(level, { repartPercent: Number($event.target.value) || null })">
              <option v-for="percent in repartPercentsFor(level)" :key="percent" :value="percent">{{ percent }}%</option>
              <option value="">Ei osale</option>
            </select>
          </label>
        </div>
      </li>
    </ol>

    <form class="new-level" novalidate @submit.prevent="create">
      <label class="field">
        Uus tase
        <input v-model.trim="newName" class="input-compact" maxlength="50" placeholder="nt Perekonnaliige">
      </label>
      <button type="submit" class="btn btn-secondary" :disabled="isBusy">Lisa tase</button>
    </form>
    <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
  </section>
</template>

<script>
import AdminLevelService from '@/api-services/AdminLevelService'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { plural } from '@/utils/format'

const REPART_PERCENTS = [100, 50]

export default {
  name: 'LevelsPanel',
  props: {
    levels: {
      type: Array,
      required: true
    }
  },
  // After every change the parent loads the levels again (member counts, deletable)
  emits: ['event-changed', 'event-close'],
  data() {
    return {
      names: this.namesOf(this.levels),
      newName: '',
      isBusy: false,
      errorMessage: ''
    }
  },
  watch: {
    levels(levels) {
      this.names = this.namesOf(levels)
    }
  },
  methods: {
    rename(level) {
      const name = this.names[level.levelId]
      if (name === level.name) {
        return
      }
      if (name === '') {
        this.names[level.levelId] = level.name
        return
      }
      this.run(AdminLevelService.updateLevel(level.levelId, { name: name, sortOrder: level.sortOrder, active: level.active }))
    },
    toggleActive(level) {
      this.run(AdminLevelService.updateLevel(level.levelId, { name: level.name, sortOrder: level.sortOrder, active: !level.active }))
    },
    // changes: { paysDues } or { repartPercent }; the server takes both together
    saveRules(level, changes) {
      this.run(AdminLevelService.updateLevel(level.levelId,
        { name: level.name, sortOrder: level.sortOrder, active: level.active, treasurer: { ...level.treasurer, ...changes } }))
    },
    // The server allows any share: another saved one is shown too
    repartPercentsFor(level) {
      const saved = level.treasurer.repartPercent
      return saved === null || REPART_PERCENTS.includes(saved) ? REPART_PERCENTS : [...REPART_PERCENTS, saved]
    },
    // The whole order is written as 1, 2, 3 …, so equal or gappy sort orders are tidied up on the way
    move(index, direction) {
      const ordered = [...this.levels]
      ;[ordered[index], ordered[index + direction]] = [ordered[index + direction], ordered[index]]
      const changes = ordered
        .map((level, position) => ({ level: level, sortOrder: position + 1 }))
        .filter(change => change.level.sortOrder !== change.sortOrder)
        .map(change => AdminLevelService.updateLevel(change.level.levelId,
          { name: change.level.name, sortOrder: change.sortOrder, active: change.level.active }))
      this.run(Promise.all(changes))
    },
    remove(level) {
      this.run(AdminLevelService.deleteLevel(level.levelId))
    },
    create() {
      if (this.newName === '') {
        this.errorMessage = 'Sisesta taseme nimi.'
        return
      }
      this.run(AdminLevelService.createLevel(this.newName).then(() => this.newName = ''))
    },
    run(request) {
      this.isBusy = true
      this.errorMessage = ''
      request
        .catch(error => {
          const errorCode = error.response && (error.response.data || {}).errorCode
          this.errorMessage = error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
          this.names = this.namesOf(this.levels)
        })
        .finally(() => {
          this.isBusy = false
          this.$emit('event-changed')
        })
    },
    plural(count, singular, pluralForm) {
      return plural(count, singular, pluralForm)
    },
    namesOf(levels) {
      return Object.fromEntries(levels.map(level => [level.levelId, level.name]))
    }
  }
}
</script>

<style scoped>
.levels-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.levels-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.levels-header h2 {
  font-size: 18px;
}

.hint {
  font-size: 14px;
}

.level-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.level-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.level-row--hidden .level-name {
  color: var(--color-text-muted);
}

.level-position {
  width: 22px;
}

.level-name {
  flex: 1 1 180px;
}

.level-count {
  min-width: 70px;
  font-size: 14px;
}

.level-rules {
  flex: 1 1 100%;
  padding: 0 0 8px 30px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 24px;
  border-bottom: 1px solid var(--color-line);
}

.dues-field,
.repart-field {
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 10px;
}

.dues-field input {
  width: 22px;
  height: 22px;
  accent-color: var(--color-primary);
}

.icon-button {
  width: var(--touch-min);
  height: var(--touch-min);
  border-radius: var(--radius-sm);
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text);
  font-size: 18px;
}

.icon-button:disabled {
  opacity: 0.3;
}

.state-toggle {
  min-height: 36px;
  min-width: 96px;
  padding: 0 12px;
  border-radius: 999px;
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text-muted);
  font-weight: 600;
}

.state-toggle--on {
  border-color: var(--color-accent);
  color: #BDEBCB;
}

.delete-link {
  min-height: 36px;
  padding: 0 4px;
  color: var(--color-debt);
}

.new-level {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 10px;
}

.new-level .field {
  flex: 1 1 220px;
}

.new-level .input-compact {
  width: 100%;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}
</style>
