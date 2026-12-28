<template>
  <!-- Which admin pages a member who is not an admin may open: any number of roles -->
  <form class="roles-form" @submit.prevent="save">
    <p class="text-muted hint">
      <template v-if="member.role === 'ADMIN'">Admin pääseb kõikjale. Rollid hakkavad kehtima siis, kui admini õigused ära võetakse.</template>
      <template v-else>Rollid avavad admini lehti, õigused liituvad. Need kehtivad ainult parooliga sisselogimisel.</template>
    </p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>
    <p v-else-if="isLoading" class="text-muted" role="status">Laen rolle…</p>
    <p v-else-if="roles.length === 0" class="text-muted">
      Rolle pole veel. <router-link :to="{ name: 'admin-roles' }">Lisa esimene roll</router-link>
    </p>

    <template v-else>
      <label v-for="role in roles" :key="role.roleId" class="role-choice">
        <input v-model="selectedIds" type="checkbox" :value="role.roleId" :disabled="isSaving">
        <span>
          {{ role.name }} <span class="text-muted">· {{ role.cityName || 'Kõik linnad' }}</span>
          <span class="text-muted role-pages">{{ pagesText(role) }}</span>
        </span>
      </label>
      <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
      <div class="form-footer">
        <span class="form-saved" role="status">{{ successMessage }}</span>
        <button type="submit" class="btn btn-secondary" :disabled="isSaving || !isChanged">Salvesta rollid</button>
      </div>
    </template>
  </form>
</template>

<script>
import AdminMemberService from '@/api-services/AdminMemberService'
import AdminRoleService from '@/api-services/AdminRoleService'
import { LEVEL_EDIT, LEVEL_VIEW, pageNames } from '@/utils/adminPages'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'

export default {
  name: 'MemberRolesForm',
  props: {
    // With roles: [{ roleId, name }]
    member: {
      type: Object,
      required: true
    }
  },
  emits: ['event-saved'],
  data() {
    return {
      roles: [],
      selectedIds: this.member.roles.map(role => role.roleId),
      isLoading: false,
      loadError: '',
      isSaving: false,
      errorMessage: '',
      successMessage: ''
    }
  },
  computed: {
    isChanged() {
      const savedIds = this.member.roles.map(role => role.roleId)
      return savedIds.length !== this.selectedIds.length || savedIds.some(roleId => !this.selectedIds.includes(roleId))
    }
  },
  watch: {
    'member.roles'(roles) {
      this.selectedIds = roles.map(role => role.roleId)
    },
    selectedIds() {
      if (this.isChanged) {
        this.successMessage = ''
      }
    }
  },
  methods: {
    load() {
      this.isLoading = true
      return AdminRoleService.getRoles()
        .then(response => this.roles = response.data)
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    save() {
      this.isSaving = true
      this.errorMessage = ''
      this.successMessage = ''
      AdminMemberService.updateRoles(this.member.memberId, this.selectedIds)
        .then(response => {
          this.$emit('event-saved', response.data)
          this.successMessage = 'Rollid salvestatud.'
        })
        .catch(error => this.errorMessage = error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error))
        .finally(() => this.isSaving = false)
    },
    // "muudab: Maksed, Kassa; vaatab: Aruanne"
    pagesText(role) {
      const edited = pageNames(role.permissions, LEVEL_EDIT)
      const viewed = pageNames(role.permissions, LEVEL_VIEW)
      return [edited && 'muudab: ' + edited, viewed && 'vaatab: ' + viewed].filter(part => part).join('; ')
    }
  },
  beforeMount() {
    this.load()
  }
}
</script>

<style scoped>
.roles-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.hint,
.role-pages {
  font-size: 14px;
}

.role-choice {
  min-height: var(--touch-min);
  display: flex;
  align-items: center;
  gap: 12px;
  font-weight: 600;
}

.role-choice input {
  flex: 0 0 auto;
  width: 22px;
  height: 22px;
  accent-color: var(--color-primary);
}

.role-choice .text-muted {
  font-weight: 400;
}

.role-pages {
  display: block;
}

.form-footer {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.form-saved {
  color: var(--color-prepaid);
}
</style>
