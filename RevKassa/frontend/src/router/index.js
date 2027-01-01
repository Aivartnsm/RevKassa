import { createRouter, createWebHistory } from 'vue-router'
import { canOpenRoute, firstAllowedRouteName, hasAdminRights } from '@/utils/adminRights'
import { getSession, isValveAllowed, ROLE_ADMIN, setNotice } from '@/utils/session'
import LoginView from '@/views/LoginView.vue'

// meta.member: needs a session (PIN or password), shows MemberNavigation.
// meta.valve: also needs valveAllowed (the admin's choice of levels, or an admin); a PIN session lasts 30 min there.
// meta.admin: needs a password session with an admin right, shows AdminNavigation. meta.page: the right that opens it
// (backend: AdminPageEnum), in the city chosen in the menu. meta.adminOnly: opens only with the ADMIN role.
// meta.cityListRoute: the page shows one record of a city; choosing another city goes to that city's list instead.
// meta.allCities: the page is not about the chosen city, so choosing another one does not load it again.
// No meta: open to everyone, no navigation (login and password links).
const routes = [
  { path: '/', name: 'login', component: LoginView },
  { path: '/set-password', name: 'set-password', component: () => import('@/views/SetPasswordView.vue') },
  { path: '/forgot-password', name: 'forgot-password', component: () => import('@/views/ForgotPasswordView.vue') },

  { path: '/buy', name: 'buy', component: () => import('@/views/BuyView.vue'), meta: { member: true } },
  { path: '/buy/customise', name: 'customise', component: () => import('@/views/CustomiseView.vue'), meta: { member: true } },
  { path: '/order', name: 'order', component: () => import('@/views/OrderView.vue'), meta: { member: true } },
  { path: '/done', name: 'done', component: () => import('@/views/DoneView.vue'), meta: { member: true } },
  { path: '/events', name: 'events', component: () => import('@/views/EventsView.vue'), meta: { member: true } },
  { path: '/account', name: 'account', component: () => import('@/views/AccountView.vue'), meta: { member: true } },
  { path: '/valve', name: 'valve', component: () => import('@/views/ValveView.vue'), meta: { member: true, valve: true } },

  { path: '/admin', name: 'admin-dashboard', component: () => import('@/views/AdminDashboardView.vue'), meta: { admin: true, page: 'DASHBOARD' } },
  { path: '/admin/products', name: 'admin-products', component: () => import('@/views/AdminProductsView.vue'), meta: { admin: true, page: 'PRODUCTS' } },
  { path: '/admin/products/:id(\\d+)', name: 'admin-product', component: () => import('@/views/AdminProductView.vue'), meta: { admin: true, page: 'PRODUCTS', cityListRoute: 'admin-products' } },
  { path: '/admin/delivery', name: 'admin-delivery', component: () => import('@/views/AdminDeliveryView.vue'), meta: { admin: true, page: 'DELIVERY' } },
  { path: '/admin/stocktake', name: 'admin-stocktake', component: () => import('@/views/AdminStocktakeView.vue'), meta: { admin: true, page: 'STOCKTAKE' } },
  { path: '/admin/payments', name: 'admin-payments', component: () => import('@/views/AdminPaymentsView.vue'), meta: { admin: true, page: 'PAYMENTS' } },
  { path: '/admin/claims', name: 'admin-claims', component: () => import('@/views/AdminClaimsView.vue'), meta: { admin: true, page: 'CLAIMS' } },
  { path: '/admin/receipts', name: 'admin-receipts', component: () => import('@/views/AdminReceiptsView.vue'), meta: { admin: true, page: 'RECEIPTS' } },
  { path: '/admin/debts', name: 'admin-debts', component: () => import('@/views/AdminDebtsView.vue'), meta: { admin: true, page: 'DEBTS' } },
  { path: '/admin/monthly-income', name: 'admin-monthly-income', component: () => import('@/views/AdminMonthlyIncomeView.vue'), meta: { admin: true, page: 'MONTHLY_INCOME' } },
  { path: '/admin/cash', name: 'admin-cash', component: () => import('@/views/AdminCashView.vue'), meta: { admin: true, page: 'CASH' } },
  { path: '/admin/organisation', name: 'admin-organisation', component: () => import('@/views/AdminOrganisationView.vue'), meta: { admin: true, page: 'PAYMENTS' } },
  { path: '/admin/members', name: 'admin-members', component: () => import('@/views/AdminMembersView.vue'), meta: { admin: true, page: 'MEMBERS' } },
  { path: '/admin/members/:id(\\d+)', name: 'admin-member', component: () => import('@/views/AdminMemberView.vue'), meta: { admin: true, page: 'MEMBERS' } },
  { path: '/admin/fees', name: 'admin-fees', component: () => import('@/views/AdminFeesView.vue'), meta: { admin: true, page: 'FEES' } },
  { path: '/admin/reparts', name: 'admin-reparts', component: () => import('@/views/AdminRepartsView.vue'), meta: { admin: true, page: 'CLAIMS' } },
  { path: '/admin/invoices', name: 'admin-invoices', component: () => import('@/views/AdminInvoicesView.vue'), meta: { admin: true, page: 'INVOICES' } },
  { path: '/admin/events', name: 'admin-events', component: () => import('@/views/AdminEventsView.vue'), meta: { admin: true, page: 'EVENTS' } },
  { path: '/admin/events/:id', name: 'admin-event', component: () => import('@/views/AdminEventView.vue'), meta: { admin: true, page: 'EVENTS', cityListRoute: 'admin-events' } },
  { path: '/admin/reports', name: 'admin-reports', component: () => import('@/views/AdminReportsView.vue'), meta: { admin: true, page: 'REPORTS' } },
  { path: '/admin/devices', name: 'admin-devices', component: () => import('@/views/AdminDevicesView.vue'), meta: { admin: true, page: 'DEVICES' } },
  { path: '/admin/cities', name: 'admin-cities', component: () => import('@/views/AdminCitiesView.vue'), meta: { admin: true, adminOnly: true } },
  { path: '/admin/roles', name: 'admin-roles', component: () => import('@/views/AdminRolesView.vue'), meta: { admin: true, adminOnly: true } },
  { path: '/admin/import', name: 'admin-import', component: () => import('@/views/AdminSheetImportView.vue'), meta: { admin: true, adminOnly: true, allCities: true } },
  { path: '/admin/logs', name: 'admin-logs', component: () => import('@/views/AdminLogsView.vue'), meta: { admin: true, page: 'LOGS' } },
  { path: '/admin/image-library', name: 'admin-image-library', component: () => import('@/views/AdminImageLibraryView.vue'), meta: { admin: true, page: 'IMAGE_LIBRARY' } },
  { path: '/admin/valve', name: 'admin-valve', component: () => import('@/views/AdminValveView.vue'), meta: { admin: true, page: 'VALVE' } },

  { path: '/:pathMatch(.*)*', redirect: { name: 'login' } }
]

const ADMIN_NEEDS_PASSWORD_NOTICE = 'Admini lehtedele logi sisse parooliga.'

const router = createRouter({
  history: createWebHistory(),
  routes
})

// The guard only reads the stored session. An expired server session is caught by the 401 interceptor.
router.beforeEach(to => {
  const session = getSession()

  if (to.meta.admin) {
    return checkAdminAccess(session, to.meta)
  }
  if (to.meta.member && session === null) {
    return { name: 'login' }
  }
  if (to.meta.valve && !isValveAllowed(session)) {
    return { name: 'buy' }
  }
  // Everyone starts at /buy: the member menu has an "Admin" tab for those with admin rights
  if (to.name === 'login' && session !== null) {
    return { name: 'buy' }
  }
  return true
})

// A page the roles do not open leads to the first one they do, so "Admin" in the member menu works for everyone with a role
function checkAdminAccess(session, routeMeta) {
  if (session === null) {
    return { name: 'login' }
  }
  if (hasAdminRights(session)) {
    return canOpenRoute(routeMeta) || { name: firstAllowedRouteName() }
  }
  if (session.role === ROLE_ADMIN) {
    setNotice(ADMIN_NEEDS_PASSWORD_NOTICE)
  }
  return { name: 'buy' }
}

export default router
