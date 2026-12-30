<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Liikmed</h1>
      <div class="page-actions">
        <button v-if="isAdmin" type="button" class="btn btn-secondary" @click="isLevelsOpen = !isLevelsOpen">Liikmetasemed</button>
        <button v-if="canEdit" type="button" class="btn btn-primary btn-header" @click="openCreateForm">Lisa liige</button>
      </div>
    </div>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <div v-if="isConflict" class="alert-danger conflict" role="alert">
      <span>Keegi muutis liiget vahepeal. Laadi uuesti.</span>
      <button type="button" class="btn btn-secondary" @click="load">Laadi uuesti</button>
    </div>
    <p v-else-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>

    <LevelsPanel v-if="isLevelsOpen" :levels="levels" @event-changed="load" @event-close="isLevelsOpen = false" />

    <section v-if="isFormOpen" class="panel" aria-label="Lisa liige">
      <h2 class="panel-title">Lisa liige</h2>
      <MemberForm :levels="levels" :cities="cities" save-label="Lisa liige" :is-saving="isSaving" :error-message="formError.message"
                  :server-invalid-field="formError.field" @event-save="createMember" @event-cancel="isFormOpen = false" />
    </section>

    <p v-if="isLoading && members.length === 0" class="text-muted" role="status">Laen liikmeid…</p>
    <template v-else>
      <div class="filters">
        <label class="field search-field">
          Otsi nime järgi
          <input v-model="searchText" class="input-compact" type="search" placeholder="nt Kuusk">
        </label>
        <label v-if="hasFormerMembers" class="former-switch">
          <input v-model="showsFormer" type="checkbox">
          Näita ka välja arvatud ja surnud ({{ formerCount }})
        </label>
      </div>
      <p v-if="shownMembers.length === 0" class="text-muted" role="status">Ühtegi liiget ei leitud.</p>

      <!-- Desktop: table with the quick actions -->
      <div v-if="shownMembers.length > 0" class="table-card members-desktop">
        <table class="data-table">
          <thead>
            <tr>
              <th>Nimi</th>
              <th>E-post</th>
              <th>Tase</th>
              <th>Roll</th>
              <th class="num">Saldo{{ cityLabel }}</th>
              <th>Olek</th>
              <th><span class="visually-hidden">Tegevused</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="member in shownMembers" :key="member.memberId" :class="{ 'row-inactive': !member.active }">
              <td class="member-name">{{ member.displayName }}</td>
              <td>
                <span class="text-muted">{{ member.email || 'E-post puudub' }}</span>
                <span v-if="needsPassword(member)" class="password-missing">
                  <StatusPill label="Parool määramata" tone="muted" />
                  <button v-if="canManage(member)" type="button" class="btn-link link-button" :disabled="busyId === member.memberId"
                          :aria-label="'Saada parooli link uuesti: ' + member.displayName" @click="sendInvite(member)">Saada link uuesti</button>
                </span>
              </td>
              <td class="text-muted">
                {{ member.levelName }}
                <StatusPill v-if="member.flatFeeClub" label="30-klubi" tone="brand" />
              </td>
              <td>{{ roleLabel(member.role) }}</td>
              <td class="num" :class="balanceClass(member)">{{ formatEuro(member.balanceCents) }}</td>
              <td>
                <StatusPill :label="member.active ? 'Aktiivne' : 'Mitteaktiivne'" :tone="member.active ? 'neutral' : 'muted'" />
                <StatusPill v-if="formerLabel(member)" :label="formerLabel(member)" tone="muted" />
              </td>
              <td class="row-actions">
                <button v-if="canManage(member)" type="button" class="btn btn-secondary btn-small" :disabled="busyId === member.memberId"
                        :aria-label="'Uus PIN: ' + member.displayName" @click="resetPin(member)">Uus PIN</button>
                <router-link :to="{ name: 'admin-member', params: { id: member.memberId } }" class="btn btn-secondary btn-small"
                             :aria-label="'Ava: ' + member.displayName">Ava</router-link>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- Phone: one row per member, the detail page has the rest -->
      <p v-if="cityLabel" class="text-muted balance-city">Saldo{{ cityLabel }}</p>
      <ul class="members-phone">
        <li v-for="member in shownMembers" :key="member.memberId">
          <router-link :to="{ name: 'admin-member', params: { id: member.memberId } }" class="member-row">
            <span class="member-row-main">
              <span class="member-name">{{ member.displayName }}</span>
              <span class="text-muted member-row-meta">
                {{ member.levelName }} · {{ roleLabel(member.role) }} · {{ member.active ? 'Aktiivne' : 'Mitteaktiivne' }}
                <template v-if="formerLabel(member)"> · {{ formerLabel(member) }}</template>
                <template v-if="needsPassword(member)"> · parool määramata</template>
              </span>
            </span>
            <span class="member-row-balance" :class="balanceClass(member)">{{ formatEuro(member.balanceCents) }}</span>
          </router-link>
        </li>
      </ul>
    </template>

    <NewPinModal v-if="shownPin" :member-name="shownPin.memberName" :pin="shownPin.pin" :message="shownPin.message"
                 @event-close="shownPin = null" />
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminLevelService from '@/api-services/AdminLevelService'
import AdminMemberService from '@/api-services/AdminMemberService'
import StatusPill from '@/components/common/StatusPill.vue'
import LevelsPanel from '@/components/forms/LevelsPanel.vue'
import MemberForm from '@/components/forms/MemberForm.vue'
import NewPinModal from '@/components/modals/NewPinModal.vue'
import { adminCityLabel } from '@/utils/adminCity'
import { canEdit, canManageMember, isAdmin } from '@/utils/adminRights'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro } from '@/utils/format'
import { formerLabel, searchMembers } from '@/utils/memberTreasurer'
import { memberErrorFor, ROLE_LABELS } from '@/utils/members'

export default {
  name: 'AdminMembersView',
  components: { LevelsPanel, MemberForm, NewPinModal, StatusPill },
  data() {
    return {
      canEdit: canEdit('MEMBERS'),
      // Only an admin changes the levels
      isAdmin: isAdmin(),
      members: [],
      searchText: '',
      showsFormer: false,
      levels: [],
      cities: [],
      isLoading: false,
      pageError: '',
      isConflict: false,
      successMessage: '',
      isFormOpen: false,
      isLevelsOpen: false,
      isSaving: false,
      formError: { message: '', field: '' },
      // The member whose quick action is running
      busyId: null,
      // { memberName, pin, message } while the PIN dialog is open
      shownPin: null
    }
  },
  computed: {
    foundMembers() {
      return searchMembers(this.members, this.searchText)
    },
    // Resigned and deceased members are hidden unless asked for
    shownMembers() {
      return this.showsFormer ? this.foundMembers : this.foundMembers.filter(member => !formerLabel(member))
    },
    hasFormerMembers() {
      return this.members.some(member => formerLabel(member))
    },
    formerCount() {
      return this.foundMembers.filter(member => formerLabel(member)).length
    },
    // Members have a balance in each city; this list shows the one chosen in the menu
    cityLabel() {
      return adminCityLabel(this.cities)
    }
  },
  methods: {
    load() {
      this.isLoading = true
      this.pageError = ''
      this.isConflict = false
      Promise.all([AdminMemberService.getMembers(), AdminLevelService.getLevels(), AdminCityService.getCities()])
        .then(([members, levels, cities]) => {
          this.members = members.data
          this.levels = levels.data
          this.cities = cities.data
        })
        .catch(error => this.pageError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    openCreateForm() {
      this.isFormOpen = true
      this.formError = { message: '', field: '' }
      this.clearMessages()
    },
    createMember(memberRequest) {
      this.isSaving = true
      this.formError = { message: '', field: '' }
      AdminMemberService.createMember(memberRequest)
        .then(response => {
          const created = response.data.member
          this.members = [...this.members, created].sort((first, second) => first.displayName.localeCompare(second.displayName, 'et'))
          this.isFormOpen = false
          if (response.data.pin === null) {
            this.successMessage = 'Liige lisatud: ' + created.displayName + '. E-post puudub, seega kutset ei saadetud ja PIN-i pole.'
            return
          }
          this.shownPin = { memberName: created.displayName, pin: response.data.pin, message: 'Kutse saadetud aadressile ' + created.email + '.' }
        })
        .catch(error => this.formError = memberErrorFor(error))
        .finally(() => this.isSaving = false)
    },
    sendInvite(member) {
      this.runQuickAction(member, AdminMemberService.sendInvite(member.memberId),
        () => this.successMessage = 'Uus parooli link saadeti aadressile ' + member.email + '. Vanad lingid ei kehti enam.')
    },
    // The PIN changes the member's version: the row is loaded again, so a later edit is not refused
    resetPin(member) {
      this.runQuickAction(member, AdminMemberService.resetPin(member.memberId), response => {
        this.shownPin = { memberName: member.displayName, pin: response.data.pin, message: '' }
        this.load()
      })
    },
    runQuickAction(member, request, onSuccess) {
      this.busyId = member.memberId
      this.clearMessages()
      request
        .then(onSuccess)
        .catch(error => {
          const shown = memberErrorFor(error)
          this.isConflict = shown.isConflict
          this.pageError = shown.message
        })
        .finally(() => this.busyId = null)
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    formerLabel(member) {
      return formerLabel(member)
    },
    needsPassword(member) {
      return Boolean(member.email) && !member.passwordSet && member.active
    },
    canManage(member) {
      return canManageMember(member)
    },
    roleLabel(role) {
      return ROLE_LABELS[role] || role
    },
    balanceClass(member) {
      return member.balanceCents < 0 ? 'text-debt' : 'text-prepaid'
    },
    replaceMember(updated) {
      this.members = this.members.map(member => (member.memberId === updated.memberId ? updated : member))
    },
    clearMessages() {
      this.successMessage = ''
      this.pageError = ''
      this.isConflict = false
    }
  },
  beforeMount() {
    this.load()
  }
}
</script>

<style scoped>
.btn-header {
  min-height: var(--touch-min);
  font-size: 17px;
}

.panel-title {
  margin-bottom: 14px;
  font-size: 18px;
}

.conflict {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px 24px;
}

.search-field {
  flex: 0 1 320px;
}

.search-field .input-compact {
  width: 100%;
}

.former-switch {
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 10px;
}

.former-switch input {
  width: 22px;
  height: 22px;
  flex: 0 0 auto;
  accent-color: var(--color-primary);
}

.data-table {
  min-width: 960px;
}

.member-name {
  font-weight: 600;
}

.row-inactive td:not(.row-actions) {
  opacity: 0.6;
}

.password-missing {
  margin-top: 4px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.link-button {
  min-height: 32px;
  padding: 0;
  font-size: 14px;
}

.row-actions {
  white-space: nowrap;
  text-align: right;
}

.row-actions .btn + .btn {
  margin-left: 6px;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}

.balance-city {
  display: none;
  text-align: right;
  font-size: 14px;
}

.members-phone {
  display: none;
  margin: 0;
  padding: 0;
  list-style: none;
  flex-direction: column;
  gap: 8px;
}

.member-row {
  min-height: 64px;
  padding: 12px 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-line);
  background: var(--color-surface);
  color: var(--color-text);
  text-decoration: none;
}

.member-row:hover {
  color: var(--color-text);
  background: var(--color-surface-raised);
}

.member-row-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.member-row-meta {
  font-size: 14px;
  font-weight: 400;
}

.member-row-balance {
  flex: 0 0 auto;
  font-weight: 700;
}

@media (max-width: 767px) {
  .members-desktop {
    display: none;
  }

  .balance-city {
    display: block;
  }

  .members-phone {
    display: flex;
  }
}
</style>
