<template>
  <!-- Who gets the sheet's rows, in which city and on which account; the admin can change both -->
  <div class="members">
    <div class="views" role="group" aria-label="Näita">
      <button v-for="option in views" :key="option.value" type="button" class="btn btn-secondary" :class="{ 'view--on': view === option.value }"
              :aria-pressed="view === option.value" @click="changeView(option.value)">{{ option.label }} ({{ option.count }})</button>
    </div>
    <label class="field">
      Otsing
      <input v-model="searchText" class="input-compact search" type="search" autocomplete="off" placeholder="nimi" @input="shownCount = pageSize">
    </label>

    <p v-if="found.length === 0" class="text-muted">Siin pole kedagi.</p>
    <div v-else class="table-card">
      <table class="data-table">
        <thead>
          <tr>
            <th>Liige</th>
            <th class="num">Võlg tabelis</th>
            <th>Linn</th>
            <th>Konto</th>
          </tr>
        </thead>
        <tbody>
          <template v-for="member in found.slice(0, shownCount)" :key="member.registerName">
            <tr class="member-row">
              <td class="name-cell">
                <span class="name">{{ member.registerName }}</span>
                <span class="text-muted meta">{{ metaOf(member) }}</span>
              </td>
              <td class="num owed-cell" :class="owedClass(member)">{{ formatEuro(member.owedCents) }}</td>
              <td>
                <select class="input-compact city" :value="cityIdOf(member)" :aria-label="'Linn: ' + member.registerName" :disabled="isDisabled"
                        @change="change(member, 'cityId', Number($event.target.value))">
                  <option v-for="city in cities" :key="city.cityId" :value="city.cityId">{{ city.name }}</option>
                </select>
                <span class="text-muted meta">{{ reasonOf(member) }}</span>
              </td>
              <td>
                <span class="account">{{ accountText(member) }}</span>
                <button type="button" class="btn-link" :aria-label="'Muuda kontot: ' + member.registerName" :aria-expanded="openName === member.registerName"
                        :disabled="isDisabled" @click="toggle(member)">{{ openName === member.registerName ? 'Sulge' : 'Muuda' }}</button>
              </td>
            </tr>
            <tr v-if="openName === member.registerName" class="account-row">
              <td colspan="4">
                <p v-if="isAccountFixed(member)" class="text-muted">
                  Sellel kontol on registris sama nimi, seega lähevad read sinna. Kui konto on kellegi teise oma, paranda enne tema nime registris Liikmete lehel.
                </p>
                <template v-else>
                  <MemberPicker :members="accounts" :selected-ids="[]" :excluded-ids="usedIds" single @event-change="chooseAccount(member, $event[0])" />
                  <p class="text-muted meta">Kellegi teise juba valitud kontot siin ei pakuta.</p>
                  <button v-if="accountIdOf(member) !== null" type="button" class="btn btn-secondary" @click="chooseAccount(member, null)">Tee uus liige</button>
                </template>
              </td>
            </tr>
          </template>
        </tbody>
      </table>
    </div>
    <button v-if="found.length > shownCount" type="button" class="btn btn-secondary more" @click="shownCount += pageSize">
      Näita veel ({{ found.length - shownCount }})
    </button>
  </div>
</template>

<script>
import MemberPicker from '@/components/forms/MemberPicker.vue'
import { owedClass } from '@/utils/debts'
import { formatEuro } from '@/utils/format'
import { pickerName } from '@/utils/memberPicker'
import {
  chosenCityId, chosenMemberId, cityReasonText, filterMembers, holdsRegisterName, MEMBER_VIEWS, memberMeta, usedAccountIds, withChoice
} from '@/utils/sheetImport'

const PAGE_SIZE = 50

export default {
  name: 'SheetMembersTable',
  components: { MemberPicker },
  props: {
    // The preview's
    members: {
      type: Array,
      required: true
    },
    // What the admin has changed (utils/sheetImport.js)
    choices: {
      type: Object,
      required: true
    },
    // The active ones
    cities: {
      type: Array,
      required: true
    },
    // The app's members
    accounts: {
      type: Array,
      required: true
    },
    isDisabled: {
      type: Boolean,
      default: false
    }
  },
  // The new choices
  emits: ['event-change'],
  data() {
    return {
      view: 'ALL',
      searchText: '',
      pageSize: PAGE_SIZE,
      shownCount: PAGE_SIZE,
      // Whose account is being chosen
      openName: ''
    }
  },
  computed: {
    views() {
      return MEMBER_VIEWS.map(option => ({ ...option, count: filterMembers(this.members, option.value, '', this.choices).length }))
    },
    found() {
      return filterMembers(this.members, this.view, this.searchText, this.choices)
    },
    usedIds() {
      return usedAccountIds(this.members, this.choices)
    }
  },
  methods: {
    changeView(view) {
      this.view = view
      this.shownCount = PAGE_SIZE
    },
    toggle(member) {
      this.openName = this.openName === member.registerName ? '' : member.registerName
    },
    chooseAccount(member, memberId) {
      this.change(member, 'memberId', memberId)
      this.openName = ''
    },
    change(member, field, value) {
      this.$emit('event-change', withChoice(this.choices, member, field, value))
    },
    accountText(member) {
      const memberId = this.accountIdOf(member)
      if (memberId === null) {
        return 'Uus liige'
      }
      const account = this.findAccount(memberId)
      return account ? pickerName(account) : member.memberName
    },
    isAccountFixed(member) {
      return holdsRegisterName(this.findAccount(member.memberId), member.registerName)
    },
    findAccount(memberId) {
      return this.accounts.find(account => account.memberId === memberId)
    },
    accountIdOf(member) {
      return chosenMemberId(member, this.choices)
    },
    cityIdOf(member) {
      return chosenCityId(member, this.choices)
    },
    reasonOf(member) {
      return cityReasonText(member, this.choices)
    },
    metaOf(member) {
      return memberMeta(member)
    },
    owedClass(member) {
      return owedClass(member.owedCents)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    }
  }
}
</script>

<style scoped>
.members {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.views {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.view--on {
  border-color: var(--color-accent);
  background: var(--color-surface-raised);
}

.search {
  width: 100%;
  max-width: 360px;
}

.name,
.account {
  font-weight: 600;
}

.account {
  margin-right: 8px;
}

.meta {
  display: block;
  font-size: 14px;
}

.city {
  width: 130px;
}

.btn-link {
  min-height: 32px;
  padding: 0;
}

.account-row td {
  background: var(--color-bg);
}

.account-row .btn {
  margin-top: 10px;
}

.more {
  align-self: flex-start;
}

/* On a phone each person is a small card: the name and the debt on the first line */
@media (max-width: 767px) {
  .data-table,
  .data-table tbody,
  .account-row,
  .account-row td {
    display: block;
  }

  .data-table thead {
    display: none;
  }

  .member-row {
    padding: 12px 14px;
    display: grid;
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
    gap: 8px 12px;
    border-bottom: 1px solid var(--color-line);
  }

  .member-row td {
    padding: 0;
    border: 0;
  }

  .name-cell {
    grid-column: 1 / -1;
    padding-right: 90px;
    overflow-wrap: anywhere;
  }

  .member-row .name-cell {
    grid-row: 1;
  }

  .member-row .owed-cell {
    grid-column: 2;
    grid-row: 1;
    align-self: start;
  }

  .search {
    max-width: none;
  }

  .btn-link {
    min-height: var(--touch-min);
  }
}
</style>
