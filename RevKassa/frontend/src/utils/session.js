import AuthService from '@/api-services/AuthService'
import NavigationService from '@/navigation/NavigationService'
import { stop as stopIdleTimer } from '@/utils/idleLogout'

// The logged-in member as GET /api/me returns it: { memberId, displayName, role, balanceCents, loginMethod,
// valveAllowed, balances: [{ cityId, cityName, balanceCents }], permissions, homeCityId, deviceCityId }. balanceCents and
// valveAllowed are about the bar tablet's city, elsewhere the home city; for a picked city see utils/memberCity.js.
// The server is always the truth; this copy only feeds the header and the route guards.
const SESSION_KEY = 'revkassa.session'
const NOTICE_KEY = 'revkassa.notice'

// Fired after saveSession, so the header shows a new balance without waiting for the next page change
export const SESSION_CHANGED_EVENT = 'revkassa-session-changed'

export const LOGIN_METHOD_PASSWORD = 'PASSWORD'
export const ROLE_ADMIN = 'ADMIN'

export function saveSession(memberSession) {
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(memberSession))
  window.dispatchEvent(new Event(SESSION_CHANGED_EVENT))
}

export function getSession() {
  const stored = sessionStorage.getItem(SESSION_KEY)
  return stored ? JSON.parse(stored) : null
}

// Admin pages need the ADMIN role and a password login: a PIN never gives admin rights
export function isAdminSession(memberSession) {
  return memberSession !== null
    && memberSession.role === ROLE_ADMIN
    && memberSession.loginMethod === LOGIN_METHOD_PASSWORD
}

// Same as the server's session timeouts (PLAN.md): 1 min after a PIN login, 30 min after a password login,
// and 30 min with a PIN while on the valve page (route meta.valve; the page tells the server so)
const PIN_IDLE_MINUTES = 1
const PASSWORD_IDLE_MINUTES = 30
const VALVE_IDLE_MINUTES = 30

export function idleMinutesFor(memberSession, route = null) {
  if (memberSession.loginMethod === LOGIN_METHOD_PASSWORD) {
    return PASSWORD_IDLE_MINUTES
  }
  return route !== null && route.meta.valve ? VALVE_IDLE_MINUTES : PIN_IDLE_MINUTES
}

// The menu shows "Valve" to members of the levels the admin chose, and to admins
export function isValveAllowed(memberSession) {
  return memberSession !== null && memberSession.valveAllowed === true
}

// A one-off message for the next page, e.g. why the guard did not open an admin page
export function setNotice(text) {
  sessionStorage.setItem(NOTICE_KEY, text)
}

export function takeNotice() {
  const notice = sessionStorage.getItem(NOTICE_KEY)
  sessionStorage.removeItem(NOTICE_KEY)
  return notice
}

// The only way out: "Logi välja", "Valmis, logi mind välja", the idle timer and the 401 interceptor all call this.
// The bar tablet is shared, so everything of the previous member (session, basket) is dropped even when the
// request fails. replace, not push: the back button must not lead to the previous member's page.
export function logout() {
  stopIdleTimer()
  return AuthService.logout()
    .catch(() => {
      // Nothing to do: the session ends on the server anyway (expired or ended), the local data goes below
    })
    .finally(() => {
      sessionStorage.clear()
      window.dispatchEvent(new Event(SESSION_CHANGED_EVENT))
      NavigationService.navigateToLogin()
    })
}
