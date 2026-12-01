<template>
  <main class="admin-page">
    <h1>Ülevaade</h1>
    <!-- Phone only: the bottom bar has no room for the pages used now and then (the desktop has "Rohkem") -->
    <nav class="phone-more" aria-label="Rohkem">
      <router-link :to="{ name: 'admin-reports' }" class="btn btn-secondary">Aruanne</router-link>
      <router-link :to="{ name: 'admin-valve' }" class="btn btn-secondary">Valve</router-link>
      <router-link :to="{ name: 'admin-image-library' }" class="btn btn-secondary">Pildikogu</router-link>
      <router-link :to="{ name: 'admin-logs' }" class="btn btn-secondary">Logid</router-link>
      <router-link :to="{ name: 'admin-devices' }" class="btn btn-secondary">Seadmed</router-link>
    </nav>

    <p v-if="isLoading && !dashboard" class="text-muted" role="status">Laen…</p>
    <div v-else-if="loadError" class="alert-danger load-error" role="alert">
      <span>{{ loadError }}</span>
      <button type="button" class="btn btn-secondary" @click="load">Proovi uuesti</button>
    </div>

    <template v-else-if="dashboard">
      <!-- Four figures, each leading to the page where it is handled -->
      <div class="stats">
        <router-link v-for="stat in stats" :key="stat.label" :to="{ name: stat.routeName }" class="stat">
          <span class="stat-label">{{ stat.label }}</span>
          <span class="stat-value" :class="stat.valueClass">{{ stat.value }}</span>
          <span class="stat-sub text-muted">{{ stat.sub }}</span>
        </router-link>
      </div>

      <div class="lists">
        <section class="list-card" aria-labelledby="stock-title">
          <h2 id="stock-title">Kontrolli laoseisu</h2>
          <p v-if="dashboard.stockToCheck.length === 0" class="empty text-muted">Kõigist toodetest on piisavalt.</p>
          <router-link v-for="product in dashboard.stockToCheck" :key="product.productId"
                       :to="{ name: 'admin-product', params: { id: product.productId } }" class="list-row">
            <span class="row-name">{{ product.name }}</span>
            <span class="row-end">
              <span class="row-number" :class="{ 'text-debt': product.stockQty < 0 }">{{ product.stockQty }}</span>
              <StatusPill v-bind="stockStatus(product)" />
            </span>
          </router-link>
        </section>

        <section class="list-card" aria-labelledby="debts-title">
          <h2 id="debts-title">Suurimad võlad</h2>
          <p v-if="dashboard.largestDebts.length === 0" class="empty text-muted">Kellelgi pole võlga.</p>
          <router-link v-for="debtor in dashboard.largestDebts" :key="debtor.memberId"
                       :to="{ name: 'admin-member', params: { id: debtor.memberId } }" class="list-row">
            <span class="row-name">
              {{ debtor.name }}
              <StatusPill v-if="!debtor.active" label="endine liige" tone="muted" />
            </span>
            <span class="row-number text-debt">{{ formatEuro(debtor.owedCents) }}</span>
          </router-link>
        </section>

        <section class="list-card" aria-labelledby="top-title">
          <h2 id="top-title">Enim ostetud sel kuul</h2>
          <p class="text-muted list-sub">{{ monthLabel }}</p>
          <p v-if="dashboard.topProducts.length === 0" class="empty text-muted">Sel kuul pole veel midagi ostetud.</p>
          <div v-for="(product, index) in dashboard.topProducts" :key="product.productId" class="list-row list-row--static">
            <span class="row-name">{{ index + 1 }}. {{ product.name }}</span>
            <span class="row-number">{{ product.quantity }} tk</span>
          </div>
          <router-link :to="{ name: 'admin-reports' }" class="list-link">Müügiaruanne ›</router-link>
        </section>

        <section class="list-card" aria-labelledby="events-title">
          <h2 id="events-title">Tulevad üritused</h2>
          <p v-if="dashboard.upcomingEvents.length === 0" class="empty text-muted">Plaanitud üritusi pole.</p>
          <router-link v-for="event in dashboard.upcomingEvents" :key="event.eventId"
                       :to="{ name: 'admin-event', params: { id: event.eventId } }" class="list-row">
            <span class="row-name-block">
              <span class="row-name">
                {{ event.name }}
                <StatusPill v-if="event.status === 'DRAFT'" label="Mustand" tone="muted" />
              </span>
              <span class="text-muted row-meta">{{ formatDate(event.startsAt) }}<template v-if="event.location"> · {{ event.location }}</template></span>
            </span>
            <span class="row-number">{{ plural(event.participantCount, 'osaleja', 'osalejat') }}</span>
          </router-link>
        </section>
      </div>

      <section class="list-card recent" aria-labelledby="recent-title">
        <h2 id="recent-title">Viimased ostud</h2>
        <p v-if="dashboard.recentPurchases.length === 0" class="empty text-muted">Oste veel pole.</p>
        <div v-else class="table-card recent-table">
          <table class="data-table">
            <thead>
              <tr>
                <th>Aeg</th>
                <th>Liige</th>
                <th>Mida osteti</th>
                <th class="num">Summa</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="purchase in dashboard.recentPurchases" :key="purchase.purchaseId"
                  :class="{ 'row-reversed': purchase.status === 'REVERSED' }">
                <td class="nowrap">{{ formatDate(purchase.createdAt) }}</td>
                <td>
                  <router-link :to="{ name: 'admin-member', params: { id: purchase.memberId } }">{{ purchase.memberName }}</router-link>
                </td>
                <td>
                  {{ linesText(purchase) }}
                  <StatusPill v-if="purchase.paymentMethod === 'CASH'" label="sularaha" tone="brand" />
                  <StatusPill v-if="purchase.status === 'REVERSED'" label="tühistatud" tone="muted" />
                </td>
                <td class="num nowrap">{{ formatEuro(purchase.totalCents) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </main>
</template>

<script>
import AdminDashboardService from '@/api-services/AdminDashboardService'
import StatusPill from '@/components/common/StatusPill.vue'
import { getErrorMessageFor } from '@/utils/errorMessages'
import { formatDate, formatEuro, formatMonth, plural } from '@/utils/format'

const STOCK_STATUS = {
  LOW: { label: 'Vähe', tone: 'brand' },
  NEGATIVE: { label: 'Vajab inventuuri', tone: 'danger' }
}

export default {
  name: 'AdminDashboardView',
  components: { StatusPill },
  data() {
    return {
      dashboard: null,
      isLoading: false,
      loadError: ''
    }
  },
  computed: {
    stats() {
      const dashboard = this.dashboard
      return [
        {
          label: 'Avatud võlad', routeName: 'admin-members', value: formatEuro(dashboard.openDebtCents),
          valueClass: dashboard.openDebtCents > 0 ? 'text-debt' : '',
          sub: dashboard.debtorCount === 1 ? '1 liige võlgneb' : dashboard.debtorCount + ' liiget võlgnevad'
        },
        {
          label: 'Kinnitamata maksed', routeName: 'admin-payments', value: String(dashboard.pendingPaymentCount),
          valueClass: dashboard.pendingPaymentCount > 0 ? 'text-prepaid' : '',
          sub: formatEuro(dashboard.pendingPaymentCents) + ' teatatud'
        },
        {
          label: 'Laos vähe', routeName: 'admin-products', value: String(dashboard.lowStockCount),
          valueClass: '', sub: 'hoiatustasemel või alla'
        },
        {
          label: 'Vajab inventuuri', routeName: 'admin-stocktake', value: String(dashboard.negativeStockCount),
          valueClass: dashboard.negativeStockCount > 0 ? 'text-debt' : '', sub: 'laoseis alla nulli'
        }
      ]
    },
    monthLabel() {
      return formatMonth(this.dashboard.month, 'long')
    }
  },
  methods: {
    load() {
      this.isLoading = true
      this.loadError = ''
      AdminDashboardService.getDashboard()
        .then(response => this.dashboard = response.data)
        .catch(error => this.loadError = getErrorMessageFor(error))
        .finally(() => this.isLoading = false)
    },
    stockStatus(product) {
      return STOCK_STATUS[product.status]
    },
    formatEuro(cents) {
      return formatEuro(cents)
    },
    // "2 × Saku, 1 × Kohv"
    linesText(purchase) {
      return purchase.lines.map(line => line.quantity + ' × ' + line.name).join(', ')
    },
    formatDate(value) {
      return formatDate(value, 'dateTime')
    },
    plural(count, singular, pluralForm) {
      return plural(count, singular, pluralForm)
    }
  },
  beforeMount() {
    this.load()
  }
}
</script>

<style scoped>
.phone-more {
  display: none;
}

@media (max-width: 767px) {
  .phone-more {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
  }
}

.load-error {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.stats {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 14px;
}

.stat {
  padding: 18px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
  color: var(--color-text);
  text-decoration: none;
}

.stat:hover {
  color: var(--color-text);
  border-color: var(--color-line-strong);
  background: var(--color-surface-raised);
}

.stat-label {
  font-weight: 600;
  color: var(--color-text-muted);
}

.stat-value {
  font-family: var(--font-display);
  font-size: 36px;
  font-weight: 700;
  line-height: 1.1;
}

.stat-sub {
  font-size: 14px;
  font-weight: 400;
}

.lists {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 20px;
  align-items: start;
}

.recent {
  margin-top: 20px;
}

.recent-table {
  border: 0;
  border-radius: 0;
}

.nowrap {
  white-space: nowrap;
}

.row-reversed td {
  color: var(--color-text-muted);
}

.row-reversed .num {
  text-decoration: line-through;
}

.list-card {
  overflow: hidden;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
}

.list-card h2 {
  padding: 16px 18px 6px;
  font-size: 19px;
}

.list-sub {
  padding: 0 18px 8px;
  font-size: 14px;
}

.empty {
  padding: 12px 18px 16px;
}

.list-row {
  min-height: var(--touch-min);
  padding: 12px 18px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  border-top: 1px solid var(--color-line);
  color: var(--color-text);
  font-weight: 400;
  text-decoration: none;
}

a.list-row:hover {
  color: var(--color-text);
  background: var(--color-surface-raised);
}

.row-name {
  font-weight: 600;
}

.row-name-block {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.row-meta {
  font-size: 14px;
}

.row-end {
  display: flex;
  align-items: center;
  gap: 10px;
}

.row-number {
  flex: 0 0 auto;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.list-link {
  display: block;
  padding: 12px 18px;
  border-top: 1px solid var(--color-line);
  text-decoration: none;
}

@media (max-width: 767px) {
  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }

  .stat {
    padding: 14px;
  }

  .stat-value {
    font-size: 28px;
  }
}
</style>
