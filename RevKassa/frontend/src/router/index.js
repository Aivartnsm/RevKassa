import { createRouter, createWebHistory } from 'vue-router'
import { getSession, isAdminSession, isValveAllowed, ROLE_ADMIN, setNotice } from '@/utils/session'
import LoginView from '@/views/LoginView.vue'

// meta.member: needs a session (PIN or password), shows MemberNavigation.
// meta.valve: also needs valveAllowed (the admin's choice of levels, or an admin); a PIN session lasts 30 min there.
// meta.admin: needs a password session with the ADMIN role, shows AdminNavigation.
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

  { path: '/admin', name: 'admin-dashboard', component: () => import('@/views/AdminDashboardView.vue'), meta: { admin: true } },
  { path: '/admin/products', name: 'admin-products', component: () => import('@/views/AdminProductsView.vue'), meta: { admin: true } },
  { path: '/admin/products/:id(\\d+)', name: 'admin-product', component: () => import('@/views/AdminProductView.vue'), meta: { admin: true } },
  { path: '/admin/delivery', name: 'admin-delivery', component: () => import('@/views/AdminDeliveryView.vue'), meta: { admin: true } },
  { path: '/admin/stocktake', name: 'admin-stocktake', component: () => import('@/views/AdminStocktakeView.vue'), meta: { admin: true } },
  { path: '/admin/payments', name: 'admin-payments', component: () => import('@/views/AdminPaymentsView.vue'), meta: { admin: true } },
  { path: '/admin/cash', name: 'admin-cash', component: () => import('@/views/AdminCashView.vue'), meta: { admin: true } },
  { path: '/admin/organisation', name: 'admin-organisation', component: () => import('@/views/AdminOrganisationView.vue'), meta: { admin: true } },
  { path: '/admin/members', name: 'admin-members', component: () => import('@/views/AdminMembersView.vue'), meta: { admin: true } },
  { path: '/admin/members/:id(\\d+)', name: 'admin-member', component: () => import('@/views/AdminMemberView.vue'), meta: { admin: true } },
  { path: '/admin/fees', name: 'admin-fees', component: () => import('@/views/AdminFeesView.vue'), meta: { admin: true } },
  { path: '/admin/invoices', name: 'admin-invoices', component: () => import('@/views/AdminInvoicesView.vue'), meta: { admin: true } },
  { path: '/admin/events', name: 'admin-events', component: () => import('@/views/AdminEventsView.vue'), meta: { admin: true } },
  { path: '/admin/events/:id', name: 'admin-event', component: () => import('@/views/AdminEventView.vue'), meta: { admin: true } },
  { path: '/admin/reports', name: 'admin-reports', component: () => import('@/views/AdminReportsView.vue'), meta: { admin: true } },
  { path: '/admin/devices', name: 'admin-devices', component: () => import('@/views/AdminDevicesView.vue'), meta: { admin: true } },
  { path: '/admin/logs', name: 'admin-logs', component: () => import('@/views/AdminLogsView.vue'), meta: { admin: true } },
  { path: '/admin/image-library', name: 'admin-image-library', component: () => import('@/views/AdminImageLibraryView.vue'), meta: { admin: true } },
  { path: '/admin/valve', name: 'admin-valve', component: () => import('@/views/AdminValveView.vue'), meta: { admin: true } },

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
    return checkAdminAccess(session)
  }
  if (to.meta.member && session === null) {
    return { name: 'login' }
  }
  if (to.meta.valve && !isValveAllowed(session)) {
    return { name: 'buy' }
  }
  // Everyone starts at /buy, admins too: the member menu has an "Admin" tab for them
  if (to.name === 'login' && session !== null) {
    return { name: 'buy' }
  }
  return true
})

function checkAdminAccess(session) {
  if (session === null) {
    return { name: 'login' }
  }
  if (isAdminSession(session)) {
    return true
  }
  if (session.role === ROLE_ADMIN) {
    setNotice(ADMIN_NEEDS_PASSWORD_NOTICE)
  }
  return { name: 'buy' }
}

export default router
