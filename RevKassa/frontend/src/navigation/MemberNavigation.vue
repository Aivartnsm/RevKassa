<template>
  <header class="member-header">
    <div class="member-brand">
      <BrandMark />
      <span class="idle-hint">{{ idleHint }}</span>
    </div>
    <div v-if="session" class="member-who">
      <span class="member-name">{{ session.displayName }}</span>
      <span class="member-balance" :class="balanceClass">{{ balanceLabel }}</span>
      <span v-if="cityLabel" class="member-city">{{ cityLabel }}</span>
    </div>
    <span class="idle-hint idle-hint--wide">{{ idleHint }}</span>

    <!-- Phone: fixed tab bar at the bottom. Tablet: buttons in the header. -->
    <nav class="member-tabs" :style="{ '--tab-count': tabs.length + 1 }" aria-label="Peamenüü">
      <router-link v-for="tab in tabs" :key="tab.routeName" :to="{ name: tab.routeName }" class="member-tab"
                   :class="{ 'member-tab--active': isActive(tab) }" :aria-current="isActive(tab) ? 'page' : null">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
             stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path v-for="path in tab.iconPaths" :key="path" :d="path"></path>
        </svg>
        <span>{{ tab.label }}</span>
      </router-link>
      <button type="button" class="member-tab member-tab--logout" :disabled="isLoggingOut" @click="logOut">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"
             stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path v-for="path in logoutIconPaths" :key="path" :d="path"></path>
        </svg>
        <span>Logi välja</span>
      </button>
    </nav>
  </header>

  <div v-if="notice" class="member-notice" role="status">{{ notice }}</div>
</template>

<script>
import BrandMark from '@/components/common/BrandMark.vue'
import { hasAdminRights } from '@/utils/adminRights'
import { formatEuro } from '@/utils/format'
import { memberBalanceCents, memberCityLabel } from '@/utils/memberCity'
import {
  getSession,
  idleMinutesFor,
  isValveAllowed,
  logout,
  SESSION_CHANGED_EVENT,
  takeNotice
} from '@/utils/session'

export default {
  name: 'MemberNavigation',
  components: { BrandMark },
  data() {
    return {
      session: getSession(),
      notice: takeNotice(),
      isLoggingOut: false,
      memberTabs: [
        {
          label: 'Osta',
          routeName: 'buy',
          activeOn: ['buy', 'customise', 'order', 'done'],
          iconPaths: ['M6 8h10v11a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2z', 'M16 10h2a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2h-2',
            'M6 8a3 3 0 0 1 3-4 3 3 0 0 1 5 0 2 2 0 0 1 2 4']
        },
        {
          label: 'Üritused',
          routeName: 'events',
          activeOn: ['events'],
          iconPaths: ['M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z', 'M3 10h18M8 3v4M16 3v4']
        },
        {
          label: 'Konto',
          routeName: 'account',
          activeOn: ['account'],
          iconPaths: ['M12 4a4 4 0 1 1 0 8 4 4 0 0 1 0-8z', 'M4 21a8 8 0 0 1 16 0']
        }
      ],
      // For members of the levels the admin chose, and admins (also with a PIN)
      valveTab: {
        label: 'Valve',
        routeName: 'valve',
        activeOn: ['valve'],
        iconPaths: ['M9 3h6v4H9z', 'M8 5H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2', 'M9 14l2 2 4-4']
      },
      // For admins and members with a role, logged in with a password: a PIN session never opens admin pages.
      // Without a right to the overview the router opens the first page they have
      adminTab: {
        label: 'Admin',
        routeName: 'admin-dashboard',
        activeOn: [],
        iconPaths: ['M12 3l8 3v6c0 4.5-3.4 8.3-8 9-4.6-.7-8-4.5-8-9V6z', 'M9 12l2 2 4-4']
      },
      logoutIconPaths: ['M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3', 'M10 16l-4-4 4-4', 'M6 12h10']
    }
  },
  computed: {
    tabs() {
      const tabs = isValveAllowed(this.session) ? [...this.memberTabs, this.valveTab] : [...this.memberTabs]
      return hasAdminRights(this.session) ? [...tabs, this.adminTab] : tabs
    },
    // In the city the member buys in; the city is named when they have more than one
    balanceCents() {
      return memberBalanceCents(this.session)
    },
    cityLabel() {
      return memberCityLabel(this.session)
    },
    balanceLabel() {
      return this.balanceCents < 0 ? 'Võlg ' + formatEuro(-this.balanceCents) : 'Ettemaks ' + formatEuro(this.balanceCents)
    },
    balanceClass() {
      if (this.balanceCents < 0) {
        return 'text-debt'
      }
      return this.balanceCents > 0 ? 'text-prepaid' : 'text-muted'
    },
    idleHint() {
      return this.session === null ? '' : 'Väljalogimine ' + idleMinutesFor(this.session, this.$route) + ' min jõudeoleku järel'
    }
  },
  watch: {
    $route() {
      this.session = getSession()
      this.notice = takeNotice()
    }
  },
  methods: {
    isActive(tab) {
      return tab.activeOn.includes(this.$route.name)
    },
    logOut() {
      this.isLoggingOut = true
      logout().finally(() => this.isLoggingOut = false)
    },
    refreshSession() {
      this.session = getSession()
    }
  },
  beforeMount() {
    window.addEventListener(SESSION_CHANGED_EVENT, this.refreshSession)
  },
  beforeUnmount() {
    window.removeEventListener(SESSION_CHANGED_EVENT, this.refreshSession)
  }
}
</script>

<style scoped>
/* Phone first: header with name and balance, tab bar fixed to the bottom */
.member-header {
  position: sticky;
  top: 0;
  z-index: 10;
  min-height: 60px;
  padding: 8px 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-bottom: 1px solid var(--color-line);
  background: var(--color-surface);
}

.member-brand {
  display: flex;
  flex-direction: column;
  gap: 2px;
  line-height: 1.1;
}

.idle-hint {
  color: var(--color-text-muted);
  font-size: 12px;
}

.idle-hint--wide {
  display: none;
}

.member-who {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  line-height: 1.15;
  min-width: 0;
  font-size: 15px;
}

.member-name {
  font-weight: 600;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.member-balance {
  font-weight: 700;
}

.member-city {
  max-width: 100%;
  overflow: hidden;
  color: var(--color-text-muted);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.member-tabs {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 10;
  height: var(--tabbar-height);
  padding-bottom: env(safe-area-inset-bottom);
  display: grid;
  grid-template-columns: repeat(var(--tab-count), minmax(0, 1fr));
  border-top: 1px solid var(--color-line);
  background: var(--color-surface);
}

.member-tab {
  min-height: var(--touch-min);
  border: 0;
  background: transparent;
  color: var(--color-text-muted);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
}

.member-tab:hover {
  color: var(--color-text);
}

.member-tab--active,
.member-tab--active:hover {
  color: var(--color-accent);
}

.member-notice {
  margin: 12px 16px 0;
  padding: 12px 14px;
  border-radius: var(--radius-md);
  background: var(--color-surface-raised);
  border: 1px solid var(--color-line-strong);
  font-size: 15px;
}

/* Bar tablet (11" landscape): everything in one header row, tabs as buttons */
@media (min-width: 1024px) {
  .member-header {
    min-height: 76px;
    padding: 0 24px;
    justify-content: flex-start;
    gap: 20px;
    --brand-mark-height: 44px;
    --brand-name-size: 28px;
  }

  .member-brand .idle-hint {
    display: none;
  }

  .member-who {
    align-items: flex-start;
    padding-left: 20px;
    border-left: 1px solid var(--color-line);
    font-size: 17px;
  }

  .idle-hint--wide {
    display: block;
    margin-left: auto;
    font-size: 14px;
  }

  .member-tabs {
    position: static;
    height: auto;
    padding-bottom: 0;
    display: flex;
    gap: 8px;
    border-top: 0;
    background: transparent;
  }

  .member-tab {
    min-height: 52px;
    padding: 0 20px;
    border-radius: var(--radius-md);
    border: 1px solid var(--color-line-strong);
    flex-direction: row;
    gap: 8px;
    color: var(--color-text);
    font-size: 17px;
  }

  .member-tab svg {
    display: none;
  }

  .member-tab:hover:not(:disabled) {
    background: var(--color-surface-raised);
  }

  .member-tab--active,
  .member-tab--active:hover:not(:disabled) {
    border-color: var(--color-primary);
    background: var(--color-primary);
    color: var(--color-text);
  }

  .member-notice {
    margin: 14px 24px 0;
  }
}
</style>
