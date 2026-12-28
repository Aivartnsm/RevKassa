import { getSession } from '@/utils/session'

// The city the admin pages work in: sent as cityId with admin requests, chosen at the top of the admin menu.
// It is kept per tab (sessionStorage), so choosing another city in one tab never redirects what is saved in another.
// localStorage only remembers the last choice for the next login; the id is not personal data.
const TAB_CITY_KEY = 'revkassa.adminCityId'
const LAST_CITY_KEY = 'revkassa.lastAdminCityId'

export const ADMIN_CITY_CHANGED_EVENT = 'revkassa-admin-city-changed'

// Every city where the member has some admin right, inactive ones too: their history stays readable
export function getAdminCityIds(memberSession) {
  const permissions = (memberSession && memberSession.permissions) || []
  return [...new Set(permissions.flatMap(permission => permission.cityIds))]
}

// This tab's city, else the last one chosen, else the home city, else the first allowed one. null = no admin rights
export function getAdminCityId() {
  const session = getSession()
  const allowedIds = getAdminCityIds(session)
  if (allowedIds.length === 0) {
    return null
  }
  const tabCityId = Number(sessionStorage.getItem(TAB_CITY_KEY))
  if (allowedIds.includes(tabCityId)) {
    return tabCityId
  }
  const cityId = [readLastCityId(), session.homeCityId].find(id => allowedIds.includes(id)) || allowedIds[0]
  // Fixed for this tab from now on, so that a choice made in another tab cannot change it
  sessionStorage.setItem(TAB_CITY_KEY, String(cityId))
  return cityId
}

export function selectAdminCity(cityId) {
  sessionStorage.setItem(TAB_CITY_KEY, String(cityId))
  saveLastCityId(cityId)
  window.dispatchEvent(new Event(ADMIN_CITY_CHANGED_EVENT))
}

// Query parameters of an admin request that works on one city
export function withAdminCity(params = {}) {
  return { cityId: getAdminCityId(), ...params }
}

// Whether the page may show every city at once (a role for all cities, or an admin)
export function seesAllCities(memberSession, page) {
  const permissions = (memberSession && memberSession.permissions) || []
  return permissions.some(permission => permission.page === page && permission.allCities)
}

// For a choice of city in a form: the chosen city if it is active, else the first active one
export function defaultActiveCityId(cities) {
  const activeCities = cities.filter(city => city.active)
  const chosen = activeCities.find(city => city.cityId === getAdminCityId()) || activeCities[0]
  return chosen ? chosen.cityId : null
}

// " · Tartu" after a heading, for what differs by city; empty while the organisation has only one
export function adminCityLabel(cities) {
  const chosen = cities.find(city => city.cityId === getAdminCityId())
  return cities.length > 1 && chosen ? ' · ' + chosen.name : ''
}

// Only a convenience: with a blocked storage the home city is the default
function readLastCityId() {
  try {
    return Number(localStorage.getItem(LAST_CITY_KEY))
  } catch {
    return null
  }
}

function saveLastCityId(cityId) {
  try {
    localStorage.setItem(LAST_CITY_KEY, String(cityId))
  } catch {
    // Not remembered, nothing else changes
  }
}
