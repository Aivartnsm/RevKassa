<template>
  <main class="admin-page">
    <div class="page-header">
      <h1>Rollid</h1>
      <button v-if="!isFormOpen" type="button" class="btn btn-primary btn-header" :disabled="isLoading" @click="openForm(null)">Lisa roll</button>
    </div>
    <p class="text-muted intro">
      Roll avab liikmele valitud admini lehed ühes või kõigis linnades. Liikmel võib olla mitu rolli, õigused liituvad.
      Rolli annad liikme vaates. Õigused kehtivad ainult parooliga sisselogimisel; admin pääseb kõikjale ilma rollita.
    </p>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="pageError" class="alert-danger" role="alert">{{ pageError }}</p>

    <section v-if="isFormOpen" ref="formPanel" class="panel" aria-labelledby="role-form-title">
      <h2 id="role-form-title" class="panel-title">{{ editedRole ? 'Muuda rolli: ' + editedRole.name : 'Lisa roll' }}</h2>
      <p v-if="editedRole && editedRole.memberCount > 0" class="text-muted panel-note">
        Muudatus kehtib kohe kõigile, kellel see roll on ({{ plural(editedRole.memberCount, 'liige', 'liiget') }}).
      </p>
      <RoleForm :key="formKey" :role="editedRole" :cities="cities" :is-saving="isBusy" :error-message="formError"
                :is-name-taken="isNameTaken" @event-save="save" @event-cancel="isFormOpen = false" />
    </section>

    <p v-if="isLoading && roles.length === 0" class="text-muted" role="status">Laen rolle…</p>
    <p v-else-if="roles.length === 0 && !pageError" class="card text-muted">Rolle pole veel lisatud.</p>
    <ul class="role-list">
      <li v-for="role in roles" :key="role.roleId" class="card role-row">
        <div class="role-main">
          <h2>{{ role.name }}</h2>
          <p class="text-muted">{{ role.cityName || 'Kõik linnad' }} · {{ plural(role.memberCount, 'liige', 'liiget') }}</p>
          <p v-if="pageNames(role, 'EDIT')"><span class="text-muted">Muudab:</span> {{ pageNames(role, 'EDIT') }}</p>
          <p v-if="pageNames(role, 'VIEW')"><span class="text-muted">Vaatab:</span> {{ pageNames(role, 'VIEW') }}</p>
        </div>
        <div class="role-actions">
          <button type="button" class="btn btn-secondary btn-small" :disabled="isBusy" :aria-label="'Muuda rolli: ' + role.name"
                  @click="openForm(role)">Muuda</button>
          <button type="button" class="btn btn-secondary btn-small" :disabled="isBusy" :aria-label="'Kustuta roll: ' + role.name"
                  @click="deletedRole = role">Kustuta</button>
        </div>
      </li>
    </ul>

    <ConfirmModal v-if="deletedRole" title="Kustutada roll?" :text="deleteText" confirm-label="Kustuta roll" :is-danger="true"
                  :is-busy="isBusy" @event-confirm="deleteRole" @event-cancel="deletedRole = null" />
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminRoleService from '@/api-services/AdminRoleService'
import RoleForm from '@/components/forms/RoleForm.vue'
import ConfirmModal from '@/components/modals/ConfirmModal.vue'
import { pageNames } from '@/utils/adminPages'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { plural } from '@/utils/format'

const HTTP_CONFLICT = 409
const ROLE_NAME_TAKEN = 165

export default {
  name: 'AdminRolesView',
  components: { ConfirmModal, RoleForm },
  data() {
    return {
      roles: [],
      cities: [],
      isLoading: false,
      isBusy: false,
      pageError: '',
      successMessage: '',
      isFormOpen: false,
      // null while a new role is added
      editedRole: null,
      // A new form for every opening, so nothing of the previous one is left in it
      formKey: 0,
      formError: '',
      isNameTaken: false,
      // The role the confirmation is about
      deletedRole: null
    }
  },
  computed: {
    deleteText() {
      const role = this.deletedRole
      const loss = role.memberCount > 0
        ? plural(role.memberCount, 'liige kaotab', 'liiget kaotavad') + ' selle rolli ja selle õigused kohe.'
        : 'Seda rolli pole kellelgi.'
      return '"' + role.name + '": ' + loss + ' Kustutamist tagasi võtta ei saa.'
    }
  },
  methods: {
    load() {
      this.isLoading = true
      return Promise.all([AdminRoleService.getRoles(), AdminCityService.getCities()])
        .then(([roles, cities]) => {
          this.roles = roles.data
          this.cities = cities.data
        })
        .catch(error => this.pageError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    openForm(role) {
      this.clearMessages()
      this.editedRole = role
      this.formKey++
      this.isFormOpen = true
      // The form is above the list: from a role further down it would open out of sight
      this.$nextTick(() => this.$refs.formPanel.scrollIntoView({ block: 'start' }))
    },
    save(roleRequest) {
      this.clearMessages()
      this.isBusy = true
      const request = this.editedRole
        ? AdminRoleService.updateRole(this.editedRole.roleId, roleRequest)
        : AdminRoleService.createRole(roleRequest)
      request
        .then(response => {
          this.successMessage = 'Roll "' + response.data.name + '" on salvestatud.'
          this.isFormOpen = false
          return this.load()
        })
        .catch(error => this.handleSaveError(error))
        .finally(() => this.isBusy = false)
    },
    deleteRole() {
      this.clearMessages()
      this.isBusy = true
      const role = this.deletedRole
      AdminRoleService.deleteRole(role.roleId)
        .then(() => {
          this.successMessage = 'Roll "' + role.name + '" on kustutatud.'
          this.isFormOpen = false
        })
        .catch(error => this.pageError = this.messageFor(error))
        .finally(() => {
          this.deletedRole = null
          this.isBusy = false
          // Also after a failure: someone else may have deleted it already
          this.load()
        })
    },
    // Someone saved in between: the list is loaded again and the form closed, so their change is not overwritten
    handleSaveError(error) {
      if (error.response && error.response.status === HTTP_CONFLICT) {
        this.isFormOpen = false
        this.pageError = 'Keegi muutis rolli vahepeal ja sinu muudatust ei salvestatud. Ava roll uuesti ja tee muudatus siis.'
        return this.load()
      }
      this.isNameTaken = Boolean(error.response) && (error.response.data || {}).errorCode === ROLE_NAME_TAKEN
      this.formError = this.messageFor(error)
    },
    pageNames(role, level) {
      return pageNames(role.permissions, level)
    },
    plural(count, singular, pluralForm) {
      return plural(count, singular, pluralForm)
    },
    clearMessages() {
      this.successMessage = ''
      this.pageError = ''
      this.formError = ''
      this.isNameTaken = false
    },
    messageFor(error) {
      return error.response ? getErrorMessage((error.response.data || {}).errorCode) : getErrorMessageFor(error)
    }
  },
  beforeMount() {
    this.load()
  }
}
</script>

<style scoped>
.intro {
  max-width: 820px;
}

.btn-header {
  min-height: var(--touch-min);
  font-size: 17px;
}

.panel {
  /* Clear of the sticky top bar on a phone */
  scroll-margin-top: 76px;
}

.panel-title {
  margin-bottom: 14px;
  font-size: 18px;
}

.panel-note {
  margin-bottom: 14px;
}

.role-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.role-row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.role-main {
  flex: 1 1 260px;
  min-width: 0;
}

.role-main h2 {
  font-size: 20px;
  overflow-wrap: anywhere;
}

.role-actions {
  display: flex;
  gap: 8px;
}

.btn-small {
  min-height: var(--touch-min);
  padding: 0 14px;
}
</style>
