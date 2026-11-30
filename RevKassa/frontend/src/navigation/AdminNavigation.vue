<template>
  <header class="admin-header">
    <div class="admin-brand">
      <BrandMark />
      <span class="admin-label">Admin</span>
    </div>

    <!-- Desktop: every admin page in the top menu -->
    <nav class="admin-tabs-desktop" aria-label="Admin">
      <router-link v-for="tab in desktopTabs" :key="tab.routeName" :to="{ name: tab.routeName }" class="admin-tab"
                   :class="{ 'admin-tab--active': isActive(tab) }" :aria-current="isActive(tab) ? 'page' : null">
        {{ tab.label }}
        <span v-if="tab.routeName === 'admin-payments' && pendingCount > 0" class="tab-badge"
              :aria-label="pendingCount + ' kinnitamata'">{{ pendingCount }}</span>
      </router-link>
    </nav>

    <div class="admin-actions">
      <!-- Admins are members too: back to the member pages -->
      <router-link :to="{ name: 'buy' }" class="btn btn-secondary">Osta</router-link>
      <button type="button" class="btn btn-secondary" :disabled="isLoggingOut" @click="logOut">Logi välja</button>
    </div>
  </header>

  <!-- Phone: the main areas in a bottom tab bar, the rest opens from inside them (as in the AdminMobile mockup) -->
  <nav class="admin-tabs-phone" aria-label="Admin">
    <router-link v-for="tab in phoneTabs" :key="tab.routeName" :to="{ name: tab.routeName }" class="admin-phone-tab"
                 :class="{ 'admin-phone-tab--active': isActive(tab) }" :aria-current="isActive(tab) ? 'page' : null">
      {{ tab.label }}
      <span v-if="tab.routeName === 'admin-payments' && pendingCount > 0" class="tab-badge"
            :aria-label="pendingCount + ' kinnitamata'">{{ pendingCount }}</span>
    </router-link>
  </nav>
</template>

<script>
import AdminPaymentService from '@/api-services/AdminPaymentService'
import BrandMark from '@/components/common/BrandMark.vue'
import { PAYMENTS_CHANGED_EVENT } from '@/utils/events'
import { logout } from '@/utils/session'

export default {
  name: 'AdminNavigation',
  components: { BrandMark },
  data() {
    return {
      isLoggingOut: false,
      // Pending member payments, as a badge on "Maksed"
      pendingCount: 0,
      desktopTabs: [
        { label: 'Ülevaade', routeName: 'admin-dashboard', activeOn: ['admin-dashboard'] },
        { label: 'Tooted', routeName: 'admin-products', activeOn: ['admin-products', 'admin-product'] },
        { label: 'Tarne', routeName: 'admin-delivery', activeOn: ['admin-delivery'] },
        { label: 'Inventuur', routeName: 'admin-stocktake', activeOn: ['admin-stocktake'] },
        { label: 'Maksed', routeName: 'admin-payments', activeOn: ['admin-payments', 'admin-organisation'] },
        { label: 'Liikmed', routeName: 'admin-members', activeOn: ['admin-members', 'admin-member'] },
        { label: 'Liikmemaks', routeName: 'admin-fees', activeOn: ['admin-fees'] },
        { label: 'Arved', routeName: 'admin-invoices', activeOn: ['admin-invoices'] },
        { label: 'Üritused', routeName: 'admin-events', activeOn: ['admin-events', 'admin-event'] },
        { label: 'Aruanne', routeName: 'admin-reports', activeOn: ['admin-reports'] },
        { label: 'Seadmed', routeName: 'admin-devices', activeOn: ['admin-devices'] }
      ],
      phoneTabs: [
        { label: 'Ülevaade', routeName: 'admin-dashboard', activeOn: ['admin-dashboard', 'admin-reports', 'admin-devices'] },
        { label: 'Maksed', routeName: 'admin-payments', activeOn: ['admin-payments', 'admin-organisation'] },
        { label: 'Ladu', routeName: 'admin-products', activeOn: ['admin-products', 'admin-product', 'admin-delivery', 'admin-stocktake'] },
        { label: 'Liikmed', routeName: 'admin-members', activeOn: ['admin-members', 'admin-member'] },
        { label: 'Tasud', routeName: 'admin-fees', activeOn: ['admin-fees', 'admin-invoices'] },
        { label: 'Üritused', routeName: 'admin-events', activeOn: ['admin-events', 'admin-event'] }
      ]
    }
  },
  watch: {
    // Counted again on every admin page change, so the badge is never far behind
    $route() {
      this.loadPendingCount()
    }
  },
  methods: {
    loadPendingCount() {
      AdminPaymentService.getPayments('PENDING')
        .then(response => this.pendingCount = response.data.length)
        .catch(() => {
          // Only a badge: a failure here must not disturb the page
        })
    },
    isActive(tab) {
      return tab.activeOn.includes(this.$route.name)
    },
    logOut() {
      this.isLoggingOut = true
      logout().finally(() => this.isLoggingOut = false)
    }
  },
  beforeMount() {
    this.loadPendingCount()
    window.addEventListener(PAYMENTS_CHANGED_EVENT, this.loadPendingCount)
  },
  beforeUnmount() {
    window.removeEventListener(PAYMENTS_CHANGED_EVENT, this.loadPendingCount)
  }
}
</script>

<style scoped>
/* "Maksed" count of pending payments. On the desktop menu it sits on the tab's corner, so the menu does not get wider. */
.admin-tab {
  position: relative;
}

.admin-tab .tab-badge {
  position: absolute;
  top: -6px;
  right: -6px;
  margin-left: 0;
}

.tab-badge {
  min-width: 22px;
  height: 22px;
  margin-left: 6px;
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

/* Desktop first: one header row with the brand, the full menu (wraps onto more rows when narrow) and "Logi välja" */
.admin-header {
  position: sticky;
  top: 0;
  z-index: 10;
  padding: 14px 24px;
  display: flex;
  align-items: center;
  gap: 12px;
  border-bottom: 1px solid var(--color-line);
  background: var(--color-surface);
  --brand-mark-height: 36px;
  --brand-name-size: 26px;
}

.admin-brand {
  display: flex;
  align-items: center;
  gap: 10px;
}

.admin-label {
  color: var(--color-text-muted);
  font-weight: 600;
}

.admin-tabs-desktop {
  flex: 1 1 0;
  min-width: 0;
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
}

.admin-tab {
  min-height: var(--touch-min);
  padding: 0 7px;
  border-radius: 10px;
  border: 1px solid transparent;
  display: inline-flex;
  align-items: center;
  color: var(--color-text);
  font-weight: 600;
  text-decoration: none;
}

.admin-tab:hover {
  color: var(--color-text);
  background: var(--color-surface-raised);
}

.admin-tab--active,
.admin-tab--active:hover {
  border-color: var(--color-primary);
  background: var(--color-primary);
}

.admin-actions {
  flex: 0 0 auto;
  display: flex;
  gap: 8px;
}

.admin-actions .btn {
  color: var(--color-text);
}

.admin-tabs-phone {
  display: none;
}

/* Narrower desktops: the active tab already says where you are, so the menu keeps to one row */
@media (max-width: 1399px) {
  .admin-label {
    display: none;
  }
}

/* Phone: compact header, six main areas in a fixed bottom tab bar */
@media (max-width: 767px) {
  .admin-header {
    min-height: 60px;
    padding: 8px 12px 8px 16px;
    justify-content: space-between;
    --brand-mark-height: 30px;
    --brand-name-size: 22px;
  }

  .admin-tabs-desktop {
    display: none;
  }

  .admin-actions .btn {
    padding: 0 12px;
  }

  .admin-tabs-phone {
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 10;
    height: var(--tabbar-height);
    padding-bottom: env(safe-area-inset-bottom);
    display: grid;
    grid-template-columns: repeat(6, minmax(0, 1fr));
    border-top: 1px solid var(--color-line);
    background: var(--color-surface);
  }

  .admin-phone-tab {
    display: flex;
    align-items: center;
    justify-content: center;
    color: var(--color-text-muted);
    font-size: 12px;
    font-weight: 600;
    text-decoration: none;
  }

  .admin-phone-tab:hover {
    color: var(--color-text);
  }

  .admin-phone-tab--active,
  .admin-phone-tab--active:hover {
    color: var(--color-accent);
  }
}
</style>
