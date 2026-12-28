<template>
  <main class="admin-page cities-page">
    <h1>Linnad</h1>
    <p class="text-muted">
      Igal linnal on oma tooted, ladu, kassa, maksed, tasud, arved ja üritused. Linna ei saa kustutada: mitteaktiivset
      linna uuteks valikuteks ei pakuta, aga selle andmed ja liikmed jäävad alles. Uuele linnale määra kohe ka ühingu
      andmed (Maksed → Ühingu andmed), liikmemaksud ja valve tasemed.
    </p>

    <p v-if="successMessage" class="form-success" role="status">{{ successMessage }}</p>
    <p v-if="errorMessage" class="alert-danger" role="alert">{{ errorMessage }}</p>
    <p v-if="isLoading && cities.length === 0" class="text-muted" role="status">Laen linnu…</p>

    <ul v-if="cities.length > 0" class="card city-list">
      <li v-for="city in cities" :key="city.cityId">
        <form class="city-row" novalidate @submit.prevent="rename(city)">
          <input v-model="names[city.cityId]" class="input-compact city-input" :class="{ 'city-input--inactive': !city.active }"
                 maxlength="50" :aria-label="'Linna nimi: ' + city.name">
          <span class="text-muted member-count">{{ plural(city.memberCount, 'liige', 'liiget') }}</span>
          <button v-if="isRenamed(city)" type="submit" class="btn btn-primary btn-small" :disabled="isBusy">Salvesta nimi</button>
          <button type="button" class="state-toggle" :class="{ 'state-toggle--on': city.active }" :aria-pressed="city.active"
                  :disabled="isBusy" :aria-label="(city.active ? 'Muuda mitteaktiivseks: ' : 'Muuda aktiivseks: ') + city.name"
                  @click="toggleActive(city)">{{ city.active ? 'Aktiivne' : 'Mitteaktiivne' }}</button>
        </form>
      </li>
    </ul>

    <form class="panel new-city" novalidate @submit.prevent="create">
      <label class="field">
        Uus linn
        <input v-model="newName" class="input-compact" maxlength="50" placeholder="nt Tartu">
      </label>
      <button type="submit" class="btn btn-primary btn-small" :disabled="isBusy">Lisa linn</button>
    </form>
  </main>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { CITIES_CHANGED_EVENT } from '@/utils/events'
import { plural } from '@/utils/format'

export default {
  name: 'AdminCitiesView',
  data() {
    return {
      cities: [],
      // The name fields by city id
      names: {},
      newName: '',
      isLoading: false,
      isBusy: false,
      errorMessage: '',
      successMessage: ''
    }
  },
  methods: {
    load() {
      this.isLoading = true
      return AdminCityService.getCities()
        .then(response => {
          this.cities = response.data
          this.names = Object.fromEntries(this.cities.map(city => [city.cityId, city.name]))
        })
        .catch(error => this.errorMessage = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    create() {
      const name = this.newName.trim()
      if (name === '') {
        this.showError('Sisesta linna nimi.')
        return
      }
      this.run(AdminCityService.createCity(name), created => {
        this.newName = ''
        this.successMessage = created.name + ' lisatud.'
      })
    },
    rename(city) {
      if (!this.isRenamed(city)) {
        return
      }
      const name = this.names[city.cityId].trim()
      if (name === '') {
        this.showError('Sisesta linna nimi.')
        return
      }
      this.run(AdminCityService.updateCity(city.cityId, { name: name, active: city.active }),
        updated => this.successMessage = 'Nimi salvestatud: ' + updated.name + '.')
    },
    toggleActive(city) {
      this.run(AdminCityService.updateCity(city.cityId, { name: city.name, active: !city.active }),
        updated => this.successMessage = updated.name + (updated.active ? ' on nüüd aktiivne.' : ' on nüüd mitteaktiivne.'))
    },
    isRenamed(city) {
      return this.names[city.cityId].trim() !== city.name
    },
    plural(count, singular, pluralForm) {
      return plural(count, singular, pluralForm)
    },
    // The menu has its own list of cities and is told to load it again
    run(request, onSuccess) {
      this.isBusy = true
      this.errorMessage = ''
      this.successMessage = ''
      request
        .then(response => {
          onSuccess(response.data)
          window.dispatchEvent(new Event(CITIES_CHANGED_EVENT))
          return this.load()
        })
        .catch(error => this.errorMessage = this.messageFor(error))
        .finally(() => this.isBusy = false)
    },
    showError(message) {
      this.successMessage = ''
      this.errorMessage = message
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
.cities-page {
  max-width: 820px;
}

.city-list {
  margin: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.city-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.city-input {
  flex: 1 1 200px;
}

.city-input--inactive {
  color: var(--color-text-muted);
}

.member-count {
  min-width: 70px;
  font-size: 14px;
}

.state-toggle {
  min-height: var(--touch-min);
  min-width: 130px;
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

.new-city {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 10px;
}

.new-city .field {
  flex: 1 1 220px;
}

.new-city .input-compact {
  width: 100%;
}

.btn-small {
  min-height: var(--touch-min);
  padding: 0 16px;
  font-size: 16px;
}
</style>
