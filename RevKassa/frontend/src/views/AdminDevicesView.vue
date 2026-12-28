<template>
  <main class="admin-page">
    <h1>Seadmed</h1>
    <p class="text-muted intro">
      PIN-koodiga saab sisse logida ainult usaldatud seadmes (baaritahvel). Mujal logivad liikmed sisse e-posti ja
      parooliga. Seadme registreerimiseks ava see leht selles seadmes, kus PIN-i klahvistik peab olema.
    </p>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="loadError" class="alert-danger" role="alert">{{ loadError }}</p>

    <template v-if="!isLoading && !loadError">
      <p v-if="isThisDeviceTrusted" class="this-device-trusted" role="status">
        See seade on usaldatud<template v-if="thisDeviceName"> ({{ thisDeviceName }})</template>: siin saab PIN-koodiga sisse logida.
      </p>
      <form v-else-if="canEdit" class="panel register-form" novalidate @submit.prevent="registerThisDevice">
        <h2>Registreeri see seade baaritahvliks</h2>
        <label class="field">
          Seadme nimi
          <input v-model.trim="newDeviceName" class="input-compact" maxlength="100" placeholder="nt Baaritahvel"
                 :aria-invalid="registerError !== ''">
        </label>
        <label class="field">
          Linn
          <select v-model="newDeviceCityId" class="input-compact">
            <option v-for="city in activeCities" :key="city.cityId" :value="city.cityId">{{ city.name }}</option>
          </select>
        </label>
        <button type="submit" class="btn btn-primary" :disabled="isRegistering">Registreeri see seade</button>
        <p class="text-muted register-hint">
          Ostud ja valve selles tahvlis on alati valitud linnas. Pärast registreerimist näidatakse selles brauseris avalehel PIN-i klahvistikku. Väljalogimine seadet ei tühista.
        </p>
        <p v-if="registerError" class="form-error" role="alert">{{ registerError }}</p>
      </form>

      <p v-if="devices.length === 0" class="text-muted">Usaldatud seadmeid pole veel.</p>
      <div v-else class="table-card">
        <table class="data-table">
          <thead>
            <tr>
              <th>Nimi</th>
              <th>Registreeritud</th>
              <th>Viimati kasutatud</th>
              <th>Olek</th>
              <th><span class="visually-hidden">Tegevus</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="device in devices" :key="device.id">
              <td class="device-name">{{ device.name }}</td>
              <td class="text-muted">{{ formatDate(device.createdAt) }} · {{ device.createdByName }}</td>
              <td class="text-muted">{{ device.lastUsedAt ? formatDate(device.lastUsedAt) : '—' }}</td>
              <td>
                <StatusPill v-if="device.revokedAt" label="Tühistatud" tone="muted" />
                <StatusPill v-else label="Usaldatud" tone="brand" />
              </td>
              <td class="actions">
                <template v-if="canEdit && !device.revokedAt">
                  <span v-if="confirmingId === device.id" class="confirm-revoke">
                    <span>Tühistada? Seal ei saa enam PIN-iga sisse.</span>
                    <button type="button" class="btn btn-secondary btn-small" @click="confirmingId = null">Loobu</button>
                    <button type="button" class="btn btn-danger btn-small" :disabled="revokingId === device.id"
                            @click="revoke(device)">Tühista</button>
                  </span>
                  <button v-else type="button" class="btn btn-secondary btn-small" :aria-label="'Tühista seade: ' + device.name"
                          @click="confirmingId = device.id">Tühista</button>
                </template>
                <span v-else-if="device.revokedAt" class="text-muted revoked-note">{{ formatDate(device.revokedAt) }} · {{ device.revokedByName }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-if="revokeError" class="form-error" role="alert">{{ revokeError }}</p>
    </template>
    <p v-if="isLoading" class="text-muted" role="status">Laen seadmeid…</p>
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminDeviceService from '@/api-services/AdminDeviceService'
import AuthService from '@/api-services/AuthService'
import StatusPill from '@/components/common/StatusPill.vue'
import { defaultActiveCityId } from '@/utils/adminCity'
import { canEdit } from '@/utils/adminRights'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate } from '@/utils/format'

const DEVICE_ALREADY_REVOKED = 119
const DEVICE_ALREADY_TRUSTED = 120

export default {
  name: 'AdminDevicesView',
  components: { StatusPill },
  data() {
    return {
      canEdit: canEdit('DEVICES'),
      devices: [],
      // From GET /api/auth/device: is THIS browser a trusted device
      isThisDeviceTrusted: false,
      thisDeviceName: '',
      isLoading: false,
      loadError: '',
      newDeviceName: '',
      cities: [],
      newDeviceCityId: null,
      isRegistering: false,
      registerError: '',
      confirmingId: null,
      revokingId: null,
      revokeError: '',
      successMessage: ''
    }
  },
  computed: {
    // Where a tablet can be registered
    activeCities() {
      return this.cities.filter(city => city.active && canEdit('DEVICES', city.cityId))
    }
  },
  methods: {
    load() {
      this.isLoading = true
      this.loadError = ''
      Promise.all([AdminDeviceService.getDevices(), AuthService.getDeviceStatus(), AdminCityService.getCities()])
        .then(([devices, status, cities]) => {
          this.devices = devices.data
          this.setThisDevice(status.data)
          this.cities = cities.data
          this.newDeviceCityId = defaultActiveCityId(this.activeCities)
        })
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    registerThisDevice() {
      if (this.newDeviceName === '') {
        this.registerError = 'Anna seadmele nimi, nt Baaritahvel.'
        return
      }
      this.isRegistering = true
      this.clearMessages()
      AdminDeviceService.registerThisDevice(this.newDeviceName, this.newDeviceCityId)
        .then(response => {
          this.successMessage = response.data.name + ' (' + response.data.cityName + ') on nüüd usaldatud seade: selles brauseris näidatakse avalehel '
            + 'PIN-i klahvistikku.'
          this.newDeviceName = ''
          this.load()
        })
        .catch(error => this.handleRegisterError(error))
        .finally(() => this.isRegistering = false)
    },
    revoke(device) {
      this.revokingId = device.id
      this.clearMessages()
      AdminDeviceService.revokeDevice(device.id)
        .then(() => {
          this.successMessage = device.name + ' tühistatud. Seal saab nüüd sisse logida ainult e-posti ja parooliga.'
          // It may have been this browser: the register form comes back then
          this.load()
        })
        .catch(error => this.handleRevokeError(error))
        .finally(() => {
          this.revokingId = null
          this.confirmingId = null
        })
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    },
    setThisDevice(status) {
      this.isThisDeviceTrusted = status.trusted
      this.thisDeviceName = status.name || ''
    },
    clearMessages() {
      this.successMessage = ''
      this.registerError = ''
      this.revokeError = ''
    },
    handleRegisterError(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      this.registerError = error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
      if (errorCode === DEVICE_ALREADY_TRUSTED) {
        this.load()
      }
    },
    handleRevokeError(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      this.revokeError = error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
      if (errorCode === DEVICE_ALREADY_REVOKED) {
        this.load()
      }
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

.this-device-trusted {
  padding: 14px 18px;
  border-radius: 14px;
  background: var(--color-surface);
  border: 1px solid var(--color-accent);
}

.register-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px;
}

.register-form h2 {
  flex: 1 1 100%;
  font-size: 18px;
}

.register-form .field {
  flex: 1 1 260px;
}

.register-form .field .input-compact {
  width: 100%;
}

.register-form .btn-primary {
  min-height: var(--touch-min);
  font-size: 17px;
}

.register-hint,
.register-form .form-error {
  flex: 1 1 100%;
  font-size: 14px;
}

.data-table {
  min-width: 760px;
}

.device-name {
  font-weight: 600;
}

.actions {
  text-align: right;
}

.confirm-revoke {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}

.revoked-note {
  font-size: 14px;
}
</style>
