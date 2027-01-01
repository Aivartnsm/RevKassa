<template>
  <!-- Finds members by name; several at once, or exactly one (single) -->
  <div class="picker" role="group" :aria-label="single ? 'Liige' : 'Liikmed'">
    <div class="picker-row">
      <label class="field search-field">
        {{ single ? 'Liige' : 'Liikmed' }}
        <input ref="searchInput" v-model="searchText" class="input-compact" type="search" autocomplete="off" :placeholder="single && selectedIds.length > 0 ? 'otsi teist liiget' : 'otsi nime järgi'"
               :aria-invalid="isInvalid" @keydown.enter.prevent="addFirstMatch">
      </label>
      <label v-if="!single && groups.length > 0" class="field">
        Lisa terve tase
        <select class="input-compact" value="" @change="addLevel($event.target)">
          <option value="">Vali tase</option>
          <option v-for="group in groups" :key="group.levelId" :value="group.levelId">{{ group.levelName }} ({{ group.memberIds.length }})</option>
        </select>
      </label>
    </div>

    <ul v-if="matches.length > 0" class="matches" aria-label="Leitud liikmed">
      <li v-for="member in matches" :key="member.memberId">
        <button type="button" class="match" @click="add([member.memberId])">
          {{ nameOf(member) }}
          <span class="text-muted">{{ metaOf(member) }}</span>
        </button>
      </li>
    </ul>
    <p v-else-if="searchText.trim() !== ''" class="text-muted note" role="status">Sellise nimega liiget pole või ta on juba valitud.</p>

    <p v-if="!single && selected.length > 1" class="text-muted note">
      Valitud {{ selected.length }} liiget
      <button type="button" class="btn-link" @click="$emit('event-change', [])">Eemalda kõik</button>
    </p>
    <ul v-if="selected.length > 0" class="chosen" aria-label="Valitud liikmed">
      <li v-for="member in selected" :key="member.memberId" class="chip">
        {{ nameOf(member) }}<span v-if="member.former" class="text-muted">(endine)</span>
        <button v-if="!single" type="button" class="chip-remove" :aria-label="'Eemalda: ' + nameOf(member)" @click="remove(member)">×</button>
      </li>
    </ul>
  </div>
</template>

<script>
import { getAdminCityId } from '@/utils/adminCity'
import { byPickerName, levelGroups, matchingMembers, pickerName } from '@/utils/memberPicker'

const MAX_MATCHES = 8

export default {
  name: 'MemberPicker',
  props: {
    members: {
      type: Array,
      required: true
    },
    selectedIds: {
      type: Array,
      required: true
    },
    // Members the search does not offer, without showing them as chosen
    excludedIds: {
      type: Array,
      default: () => []
    },
    single: {
      type: Boolean,
      default: false
    },
    isInvalid: {
      type: Boolean,
      default: false
    }
  },
  // The new list of chosen ids
  emits: ['event-change'],
  data() {
    return {
      searchText: ''
    }
  },
  computed: {
    matches() {
      return matchingMembers(this.members, this.searchText, [...this.selectedIds, ...this.excludedIds], MAX_MATCHES)
    },
    selected() {
      return this.members.filter(member => this.selectedIds.includes(member.memberId)).sort(byPickerName)
    },
    groups() {
      return levelGroups(this.members, getAdminCityId())
    }
  },
  methods: {
    add(memberIds) {
      this.$emit('event-change', this.single ? memberIds : [...new Set([...this.selectedIds, ...memberIds])])
      this.searchText = ''
      this.focus()
    },
    // Also called by the form around it
    focus() {
      this.$refs.searchInput.focus()
    },
    addFirstMatch() {
      if (this.matches.length > 0) {
        this.add([this.matches[0].memberId])
      }
    },
    addLevel(select) {
      const group = this.groups.find(candidate => candidate.levelId === Number(select.value))
      select.value = ''
      if (group) {
        this.add(group.memberIds)
      }
    },
    remove(member) {
      this.$emit('event-change', this.selectedIds.filter(id => id !== member.memberId))
    },
    nameOf(member) {
      return pickerName(member)
    },
    metaOf(member) {
      const state = member.active ? '' : ' · mitteaktiivne'
      return member.levelName + ' · ' + member.homeCityName + (member.former ? ' · välja arvatud või surnud' : state)
    }
  }
}
</script>

<style scoped>
.picker {
  flex: 1 1 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.picker-row {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
}

.field {
  flex: 1 1 180px;
}

.search-field {
  flex: 2 1 260px;
}

.field .input-compact {
  width: 100%;
}

.matches,
.chosen {
  margin: 0;
  padding: 0;
  list-style: none;
}

.matches {
  border: 1px solid var(--color-line-strong);
  border-radius: var(--radius-sm);
  overflow: hidden;
}

.match {
  width: 100%;
  min-height: var(--touch-min);
  padding: 6px 12px;
  border: 0;
  background: transparent;
  color: var(--color-text);
  font-weight: 600;
  text-align: left;
}

.match:hover,
.match:focus-visible {
  background: var(--color-surface-raised);
}

.match .text-muted {
  margin-left: 6px;
  font-size: 14px;
  font-weight: 400;
}

.note {
  font-size: 14px;
}

.note .btn-link {
  min-height: 32px;
}

.chosen {
  max-height: 220px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  overflow-y: auto;
}

.chip {
  min-height: 38px;
  padding: 0 14px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border-radius: 999px;
  background: var(--color-surface-raised);
  font-weight: 600;
}

.chip-remove {
  width: 36px;
  height: 38px;
  margin-right: -12px;
  border: 0;
  background: transparent;
  color: var(--color-text-muted);
  font-size: 20px;
}
</style>
