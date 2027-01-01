<template>
  <!-- Phone and tablet: a slim bar with the brand and a button that opens the menu as a drawer -->
  <header class="admin-topbar">
    <BrandMark />
    <span v-if="chosenCityName" class="topbar-city">{{ chosenCityName }}</span>
    <button type="button" class="menu-button" :aria-expanded="isDrawerOpen" aria-controls="admin-sidebar"
            aria-label="Ava menüü" @click="isDrawerOpen = true">
      <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
           stroke-linecap="round" aria-hidden="true">
        <path d="M4 6h16M4 12h16M4 18h16"></path>
      </svg>
      <span v-if="pendingCount > 0" class="tab-badge menu-badge" :aria-label="pendingCount + ' kinnitamata'">
        {{ pendingCount }}
      </span>
    </button>
  </header>

  <div v-if="isDrawerOpen" class="drawer-backdrop" aria-hidden="true" @click="isDrawerOpen = false"></div>

  <!-- Desktop: always on the left. Phone and tablet: slides in from the left. -->
  <aside id="admin-sidebar" class="admin-sidebar" :class="{ 'admin-sidebar--open': isDrawerOpen }">
    <div class="sidebar-brand">
      <BrandMark />
      <button type="button" class="close-button" aria-label="Sulge menüü" @click="isDrawerOpen = false">✕</button>
    </div>
    <span class="sidebar-label">Admin</span>

    <!-- Every page below shows this city; with only one there is nothing to choose -->
    <label v-if="cities.length > 1" class="city-choice">
      Linn
      <select class="input-compact" :value="cityId" @change="chooseCity(Number($event.target.value))">
        <option v-for="city in cities" :key="city.cityId" :value="city.cityId">
          {{ city.name }}{{ city.active ? '' : ' (mitteaktiivne)' }}
        </option>
      </select>
    </label>
    <span v-else-if="chosenCityName" class="city-name">{{ chosenCityName }}</span>

    <nav class="sidebar-nav" aria-label="Admin">
      <router-link v-if="canOpen(dashboardLink)" :to="{ name: dashboardLink.routeName }" class="nav-link nav-link--top"
                   :class="{ 'nav-link--active': isActive(dashboardLink) }"
                   :aria-current="isActive(dashboardLink) ? 'page' : null">
        <NavIcon :paths="dashboardLink.iconPaths" />
        <span>{{ dashboardLink.label }}</span>
      </router-link>

      <!-- Pages grouped by who looks after them; a group opens by itself when one of its pages is shown -->
      <div v-for="group in visibleGroups" :key="group.key" class="nav-group">
        <button type="button" class="group-toggle" :class="{ 'group-toggle--current': isGroupActive(group) }"
                :aria-expanded="isGroupOpen(group)" :aria-controls="'nav-group-' + group.key"
                @click="toggleGroup(group)">
          <NavIcon :paths="group.iconPaths" />
          <span class="group-label">{{ group.label }}</span>
          <span v-if="!isGroupOpen(group) && groupBadge(group) > 0" class="tab-badge">{{ groupBadge(group) }}</span>
          <svg class="chevron" :class="{ 'chevron--open': isGroupOpen(group) }" width="16" height="16"
               viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round"
               stroke-linejoin="round" aria-hidden="true">
            <path d="M9 6l6 6-6 6"></path>
          </svg>
        </button>
        <div v-show="isGroupOpen(group)" :id="'nav-group-' + group.key" class="group-links">
          <router-link v-for="link in group.links" :key="link.routeName" :to="{ name: link.routeName }"
                       class="nav-link" :class="{ 'nav-link--active': isActive(link) }"
                       :aria-current="isActive(link) ? 'page' : null">
            <span>{{ link.label }}</span>
            <span v-if="link.routeName === 'admin-payments' && pendingCount > 0" class="tab-badge"
                  :aria-label="pendingCount + ' kinnitamata'">{{ pendingCount }}</span>
          </router-link>
        </div>
      </div>
    </nav>

    <div class="sidebar-actions">
      <!-- Everyone here is a member too: back to the member pages -->
      <router-link :to="{ name: 'buy' }" class="btn btn-secondary">Osta</router-link>
      <button type="button" class="btn btn-secondary" :disabled="isLoggingOut" @click="logOut">Logi välja</button>
    </div>
  </aside>
</template>

<script>
import AdminCityService from '@/api-services/AdminCityService'
import AdminPaymentService from '@/api-services/AdminPaymentService'
import MeService from '@/api-services/MeService'
import BrandMark from '@/components/common/BrandMark.vue'
import NavIcon from '@/components/common/NavIcon.vue'
import { getAdminCityIds, selectAdminCity } from '@/utils/adminCity'
import { canOpenRoute, canView } from '@/utils/adminRights'
import { CITIES_CHANGED_EVENT, PAYMENTS_CHANGED_EVENT } from '@/utils/events'
import { getSession, logout, saveSession, SESSION_CHANGED_EVENT } from '@/utils/session'

const OPEN_GROUPS_KEY = 'revkassa.adminOpenGroups'

export default {
  name: 'AdminNavigation',
  components: { BrandMark, NavIcon },
  props: {
    // The city the admin pages work in; null when the member has no admin rights
    cityId: {
      type: Number,
      default: null
    }
  },
  data() {
    return {
      // Counts up when the rights may have changed (another city, a new session), so the links are chosen again
      rightsVersion: 0,
      isLoggingOut: false,
      isDrawerOpen: false,
      // The cities where the member has some admin right
      cities: [],
      // Pending member payments, as a badge on "Maksed" (and on "Finants" while it is closed)
      pendingCount: 0,
      openGroupKeys: readOpenGroups(),
      dashboardLink: {
        label: 'Ülevaade',
        routeName: 'admin-dashboard',
        activeOn: ['admin-dashboard'],
        iconPaths: ['M4 4h7v7H4z', 'M13 4h7v4h-7z', 'M13 10h7v10h-7z', 'M4 13h7v7H4z']
      },
      groups: [
        {
          key: 'finants',
          label: 'Finants',
          iconPaths: ['M3 7h18v12H3z', 'M3 11h18', 'M16 15h2'],
          links: [
            { label: 'Maksed', routeName: 'admin-payments', activeOn: ['admin-payments', 'admin-organisation'] },
            { label: 'Nõuded', routeName: 'admin-claims', activeOn: ['admin-claims'] },
            { label: 'Laekumised', routeName: 'admin-receipts', activeOn: ['admin-receipts'] },
            { label: 'Võlad', routeName: 'admin-debts', activeOn: ['admin-debts'] },
            { label: 'Igakuised tulud', routeName: 'admin-monthly-income', activeOn: ['admin-monthly-income'] },
            { label: 'Kassa', routeName: 'admin-cash', activeOn: ['admin-cash'] },
            { label: 'Arved', routeName: 'admin-invoices', activeOn: ['admin-invoices'] },
            { label: 'Liikmemaks', routeName: 'admin-fees', activeOn: ['admin-fees'] },
            { label: 'Repart', routeName: 'admin-reparts', activeOn: ['admin-reparts'] },
            { label: 'Aruanne', routeName: 'admin-reports', activeOn: ['admin-reports'] }
          ]
        },
        {
          key: 'ollekassa',
          label: 'Õllekassa',
          iconPaths: ['M6 8h10v11a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2z', 'M16 10h2a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2h-2',
            'M6 8a3 3 0 0 1 3-4 3 3 0 0 1 5 0 2 2 0 0 1 2 4'],
          links: [
            { label: 'Tooted', routeName: 'admin-products', activeOn: ['admin-products', 'admin-product'] },
            { label: 'Tarne', routeName: 'admin-delivery', activeOn: ['admin-delivery'] },
            { label: 'Inventuur', routeName: 'admin-stocktake', activeOn: ['admin-stocktake'] },
            { label: 'Valve', routeName: 'admin-valve', activeOn: ['admin-valve'] },
            { label: 'Pildikogu', routeName: 'admin-image-library', activeOn: ['admin-image-library'] }
          ]
        },
        {
          key: 'uritused',
          label: 'Üritused',
          iconPaths: ['M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z', 'M3 10h18M8 3v4M16 3v4'],
          links: [
            { label: 'Üritused', routeName: 'admin-events', activeOn: ['admin-events', 'admin-event'] }
          ]
        },
        {
          key: 'liikmed',
          label: 'Liikmed',
          iconPaths: ['M9 4a4 4 0 1 1 0 8 4 4 0 0 1 0-8z', 'M2 21a7 7 0 0 1 14 0', 'M16 4a4 4 0 0 1 0 8',
            'M18 14a7 7 0 0 1 4 7'],
          links: [
            { label: 'Liikmed', routeName: 'admin-members', activeOn: ['admin-members', 'admin-member'] }
          ]
        },
        {
          key: 'susteem',
          label: 'Süsteem',
          iconPaths: ['M12 9a3 3 0 1 1 0 6 3 3 0 0 1 0-6z',
            'M19 12a7 7 0 0 0-.1-1.2l2-1.6-2-3.4-2.4 1a7 7 0 0 0-2-1.2L14 3h-4l-.5 2.6a7 7 0 0 0-2 1.2l-2.4-1-2 3.4 2 1.6a7 7 0 0 0 0 2.4l-2 1.6 2 3.4 2.4-1a7 7 0 0 0 2 1.2L10 21h4l.5-2.6a7 7 0 0 0 2-1.2l2.4 1 2-3.4-2-1.6c.1-.4.1-.8.1-1.2z'],
          links: [
            { label: 'Logid', routeName: 'admin-logs', activeOn: ['admin-logs'] },
            { label: 'Linnad', routeName: 'admin-cities', activeOn: ['admin-cities'] },
            { label: 'Rollid', routeName: 'admin-roles', activeOn: ['admin-roles'] },
            { label: 'Seadmed', routeName: 'admin-devices', activeOn: ['admin-devices'] },
            { label: 'Laekuri tabel', routeName: 'admin-import', activeOn: ['admin-import'] }
          ]
        }
      ]
    }
  },
  computed: {
    // Only the pages that open in the chosen city; a group without any is left out
    visibleGroups() {
      return this.groups
        .map(group => ({ ...group, links: group.links.filter(link => this.canOpen(link)) }))
        .filter(group => group.links.length > 0)
    },
    chosenCityName() {
      const chosen = this.cities.find(city => city.cityId === this.cityId)
      return chosen ? chosen.name : ''
    }
  },
  watch: {
    cityId() {
      this.refreshRights()
      this.loadPendingCount()
    },
    // Counted again on every admin page change, so the badge is never far behind
    $route() {
      this.loadPendingCount()
      this.openActiveGroup()
      this.isDrawerOpen = false
    }
  },
  methods: {
    loadCities() {
      AdminCityService.getCities()
        .then(response => {
          const allowedIds = getAdminCityIds(getSession())
          this.cities = response.data.filter(city => allowedIds.includes(city.cityId))
        })
        .catch(() => {
          // The pages work without the names, in the city chosen before
        })
    },
    // A new city also has to appear among the session's rights before it can be chosen
    reloadCities() {
      MeService.getMe()
        .then(response => {
          saveSession(response.data)
          this.loadCities()
        })
        .catch(() => {
          // The list stays as it was until the next page load
        })
    },
    // A product or an event belongs to one city: its page is left for the list before the city changes
    chooseCity(cityId) {
      const listRoute = this.$route.meta.cityListRoute
      const leavePage = listRoute ? this.$router.push({ name: listRoute }) : Promise.resolve()
      leavePage.then(() => {
        selectAdminCity(cityId)
        this.isDrawerOpen = false
      })
    },
    loadPendingCount() {
      if (!canView('PAYMENTS')) {
        this.pendingCount = 0
        return
      }
      AdminPaymentService.getPayments('PENDING')
        .then(response => this.pendingCount = response.data.length)
        .catch(() => {
          // Only a badge: a failure here must not disturb the page
        })
    },
    canOpen(link) {
      return this.rightsVersion >= 0 && canOpenRoute(this.$router.resolve({ name: link.routeName }).meta)
    },
    refreshRights() {
      this.rightsVersion++
    },
    isActive(link) {
      return link.activeOn.includes(this.$route.name)
    },
    isGroupActive(group) {
      return group.links.some(link => this.isActive(link))
    },
    isGroupOpen(group) {
      return this.openGroupKeys.includes(group.key)
    },
    toggleGroup(group) {
      this.openGroupKeys = this.isGroupOpen(group)
        ? this.openGroupKeys.filter(key => key !== group.key)
        : [...this.openGroupKeys, group.key]
      saveOpenGroups(this.openGroupKeys)
    },
    // The group of the page shown opens by itself, so the active page is visible in the menu
    openActiveGroup() {
      const activeGroup = this.groups.find(group => this.isGroupActive(group))
      if (activeGroup && !this.isGroupOpen(activeGroup)) {
        this.openGroupKeys = [...this.openGroupKeys, activeGroup.key]
        saveOpenGroups(this.openGroupKeys)
      }
    },
    groupBadge(group) {
      return group.links.some(link => link.routeName === 'admin-payments') ? this.pendingCount : 0
    },
    closeDrawerOnEscape(event) {
      if (event.key === 'Escape') {
        this.isDrawerOpen = false
      }
    },
    logOut() {
      this.isLoggingOut = true
      logout().finally(() => this.isLoggingOut = false)
    }
  },
  beforeMount() {
    this.loadCities()
    this.loadPendingCount()
    this.openActiveGroup()
    window.addEventListener(SESSION_CHANGED_EVENT, this.refreshRights)
    window.addEventListener(CITIES_CHANGED_EVENT, this.reloadCities)
    window.addEventListener(PAYMENTS_CHANGED_EVENT, this.loadPendingCount)
    document.addEventListener('keydown', this.closeDrawerOnEscape)
  },
  beforeUnmount() {
    window.removeEventListener(SESSION_CHANGED_EVENT, this.refreshRights)
    window.removeEventListener(CITIES_CHANGED_EVENT, this.reloadCities)
    window.removeEventListener(PAYMENTS_CHANGED_EVENT, this.loadPendingCount)
    document.removeEventListener('keydown', this.closeDrawerOnEscape)
  }
}

// Which groups the admin left open: only a convenience, so a blocked storage just means all closed
function readOpenGroups() {
  try {
    const stored = JSON.parse(localStorage.getItem(OPEN_GROUPS_KEY))
    return Array.isArray(stored) ? stored : []
  } catch {
    return []
  }
}

function saveOpenGroups(keys) {
  try {
    localStorage.setItem(OPEN_GROUPS_KEY, JSON.stringify(keys))
  } catch {
    // Not remembered, nothing else changes
  }
}
</script>

<style scoped>
.tab-badge {
  min-width: 22px;
  height: 22px;
  margin-left: auto;
  padding: 0 6px;
  border-radius: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--color-gold);
  color: #1A1408;
  font-size: 13px;
  font-weight: 700;
}

/* Desktop first: the menu is a column on the left, as tall as the screen, and scrolls on its own */
.admin-topbar,
.drawer-backdrop,
.close-button {
  display: none;
}

.admin-sidebar {
  position: sticky;
  top: 0;
  flex: 0 0 var(--sidebar-width);
  width: var(--sidebar-width);
  height: 100vh;
  height: 100dvh;
  padding: 20px 14px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  overflow-y: auto;
  border-right: 1px solid var(--color-line);
  background: var(--color-surface);
  --brand-mark-height: 34px;
  --brand-name-size: 24px;
}

.sidebar-brand {
  padding: 0 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.sidebar-label {
  padding: 2px 8px 14px;
  color: var(--color-text-muted);
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.city-choice,
.city-name {
  padding: 0 8px 14px;
  font-weight: 600;
}

.city-choice {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.city-choice .input-compact {
  width: 100%;
}

.sidebar-nav {
  flex: 1 0 auto;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.nav-link,
.group-toggle {
  min-height: var(--touch-min);
  padding: 0 10px;
  border-radius: 10px;
  border: 0;
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  background: transparent;
  color: var(--color-text);
  font: inherit;
  font-weight: 600;
  text-align: left;
  text-decoration: none;
  cursor: pointer;
}

.nav-link:hover,
.group-toggle:hover {
  color: var(--color-text);
  background: var(--color-surface-raised);
}

.nav-link--active,
.nav-link--active:hover {
  background: var(--color-primary);
}

.group-toggle {
  margin-top: 6px;
}

.group-label {
  flex: 1 1 auto;
}

/* A closed group that holds the page shown: its name in the accent colour */
.group-toggle--current {
  color: var(--color-accent);
}

.group-toggle--current:hover {
  color: var(--color-accent);
}

.chevron {
  flex: 0 0 auto;
  color: var(--color-text-muted);
  transition: transform 0.15s ease;
}

.chevron--open {
  transform: rotate(90deg);
}

.group-links {
  margin-left: 19px;
  padding-left: 10px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  border-left: 1px solid var(--color-line);
}

.group-links .nav-link {
  min-height: 40px;
  font-weight: 500;
}

.group-links .nav-link--active {
  font-weight: 600;
}

:deep(.nav-icon) {
  flex: 0 0 auto;
  color: var(--color-accent);
}

.nav-link--active :deep(.nav-icon) {
  color: var(--color-text);
}

.sidebar-actions {
  padding-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.sidebar-actions .btn {
  width: 100%;
  color: var(--color-text);
}

/* Phone and tablet: a slim bar on top, the same menu as a drawer from the left */
@media (max-width: 1023px) {
  .admin-topbar {
    position: sticky;
    top: 0;
    z-index: 10;
    min-height: 60px;
    padding: 8px 8px 8px 16px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    border-bottom: 1px solid var(--color-line);
    background: var(--color-surface);
    --brand-mark-height: 30px;
    --brand-name-size: 22px;
  }

  .topbar-city {
    min-width: 0;
    margin-left: auto;
    padding: 0 8px;
    overflow: hidden;
    color: var(--color-text-muted);
    font-weight: 600;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .menu-button,
  .close-button {
    position: relative;
    min-width: var(--touch-min);
    min-height: var(--touch-min);
    border: 0;
    border-radius: 10px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    background: transparent;
    color: var(--color-text);
    font-size: 20px;
    cursor: pointer;
  }

  .menu-button:hover,
  .close-button:hover {
    background: var(--color-surface-raised);
  }

  .menu-badge {
    position: absolute;
    top: 2px;
    right: 0;
  }

  .drawer-backdrop {
    position: fixed;
    inset: 0;
    z-index: 30;
    display: block;
    background: rgba(0, 0, 0, 0.6);
  }

  .admin-sidebar {
    position: fixed;
    left: 0;
    z-index: 31;
    width: min(300px, 85vw);
    padding-bottom: calc(20px + env(safe-area-inset-bottom));
    box-shadow: 8px 0 24px rgba(0, 0, 0, 0.5);
    transform: translateX(-100%);
    visibility: hidden;
    transition: transform 0.2s ease, visibility 0.2s;
  }

  .admin-sidebar--open {
    transform: translateX(0);
    visibility: visible;
  }

  .close-button {
    display: inline-flex;
  }
}
</style>
