import { getAdminCityId } from '@/utils/adminCity'
import { ADMIN_PAGE_GROUPS, LEVEL_EDIT } from '@/utils/adminPages'
import { getSession, isAdminSession } from '@/utils/session'

// What the logged-in member may do on the admin pages, from session.permissions (an admin has every page there; a PIN
// session has none). A right counts in one city, by default the one chosen in the admin menu. The server checks every
// request again: this only keeps pages and buttons that would be refused out of sight.

// The "Admin" button of the member menu
export function hasAdminRights(memberSession) {
  return memberSession !== null && (memberSession.permissions || []).length > 0
}

export function canView(page, cityId = getAdminCityId()) {
  return permissionsIn(cityId).some(permission => permission.page === page)
}

export function canEdit(page, cityId = getAdminCityId()) {
  return permissionsIn(cityId).some(permission => permission.page === page && permission.level === LEVEL_EDIT)
}

// Cities, roles, levels and payment details are changed only by the ADMIN role
export function isAdmin() {
  return isAdminSession(getSession())
}

// routeMeta: meta.page of an admin route, or meta.adminOnly
export function canOpenRoute(routeMeta) {
  return routeMeta.adminOnly ? isAdmin() : canView(routeMeta.page)
}

// The first page in menu order that opens in the chosen city; null = none
export function firstAllowedRouteName() {
  const allowed = ADMIN_PAGE_GROUPS.flatMap(group => group.pages).find(({ page }) => canView(page))
  return allowed ? allowed.routeName : null
}

// Members with admin rights of their own (ADMIN or any role) are managed only by an admin
export function canManageMember(member) {
  return canEdit('MEMBERS') && (isAdmin() || (member.role !== 'ADMIN' && member.roles.length === 0))
}

function permissionsIn(cityId) {
  const session = getSession()
  const permissions = (session && session.permissions) || []
  return permissions.filter(permission => permission.cityIds.includes(cityId))
}
