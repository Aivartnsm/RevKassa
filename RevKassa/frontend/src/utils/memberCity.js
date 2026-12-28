import { getSession, SESSION_CHANGED_EVENT } from '@/utils/session'

// The city the member buys in: on a bar tablet always the tablet's, elsewhere the one picked on the buy page, else the
// home city. The pick is kept per tab like the basket; localStorage remembers it for the same member's next login
// (with the member id, so on a shared computer nobody buys in the city someone else picked).
const TAB_CITY_KEY = 'revkassa.memberCity'
const LAST_CITY_KEY = 'revkassa.lastMemberCity'

export function isOnTablet(session = getSession()) {
  return Boolean(session && session.deviceCityId)
}

// { cityId, cityName }; null when nobody is logged in
export function getMemberCity(session = getSession()) {
  if (session === null) {
    return null
  }
  const picked = pickedCity(session)
  const cityId = picked ? picked.cityId : baseCityId(session)
  const known = (session.balances || []).find(balance => balance.cityId === cityId)
  return { cityId: cityId, cityName: known ? known.cityName : (picked ? picked.cityName : '') }
}

// Without a pick nothing is sent: the server then takes the tablet's or the home city, also when that is inactive
export function withMemberCity(session = getSession()) {
  const picked = session && pickedCity(session)
  return picked ? { cityId: picked.cityId } : {}
}

// city: { cityId, name } from GET /api/cities; null = back to the home city
export function selectMemberCity(city) {
  const session = getSession()
  const picked = city ? { memberId: session.memberId, cityId: city.cityId, cityName: city.name } : null
  sessionStorage.setItem(TAB_CITY_KEY, JSON.stringify(picked))
  saveLastPick(picked)
  window.dispatchEvent(new Event(SESSION_CHANGED_EVENT))
}

// Every city's balance, the home city first; the city picked now is there too, so it can be paid into ahead
export function memberBalances(session = getSession()) {
  if (session === null) {
    return []
  }
  const balances = session.balances || []
  const city = getMemberCity(session)
  return balances.some(balance => balance.cityId === city.cityId) ? balances : [...balances, { ...city, balanceCents: 0 }]
}

// In the city the member buys in
export function memberBalanceCents(session = getSession()) {
  const city = getMemberCity(session)
  const balance = memberBalances(session).find(cityBalance => cityBalance.cityId === (city && city.cityId))
  return balance ? balance.balanceCents : 0
}

// The city's name for a label; empty for a member with only one city, who does not need it
export function memberCityLabel(session = getSession()) {
  return memberBalances(session).length > 1 ? getMemberCity(session).cityName : ''
}

// The session after a purchase or its undo: only the balance of the city it was made in changes
export function withCityBalance(session, city, balanceCents) {
  const updated = { cityId: city.cityId, cityName: city.cityName, balanceCents: balanceCents }
  const balances = session.balances || []
  const isKnown = balances.some(balance => balance.cityId === city.cityId)
  return {
    ...session,
    balanceCents: city.cityId === baseCityId(session) ? balanceCents : session.balanceCents,
    balances: isKnown ? balances.map(balance => (balance.cityId === city.cityId ? updated : balance)) : [...balances, updated]
  }
}

// The tablet's or the home city: the one session.balanceCents and the valve page are about
export function baseCityId(session) {
  return session.deviceCityId || session.homeCityId
}

function pickedCity(session) {
  if (isOnTablet(session)) {
    return null
  }
  const stored = sessionStorage.getItem(TAB_CITY_KEY)
  let picked = stored === null ? readLastPick() : JSON.parse(stored)
  if (picked && (picked.memberId !== session.memberId || picked.cityId === session.homeCityId)) {
    picked = null
  }
  if (stored === null) {
    // Fixed for this tab from now on, so that a pick in another tab cannot change it
    sessionStorage.setItem(TAB_CITY_KEY, JSON.stringify(picked))
  }
  return picked
}

// Only a convenience: with a blocked storage the home city is the default
function readLastPick() {
  try {
    return JSON.parse(localStorage.getItem(LAST_CITY_KEY))
  } catch {
    return null
  }
}

function saveLastPick(picked) {
  try {
    localStorage.setItem(LAST_CITY_KEY, JSON.stringify(picked))
  } catch {
    // Not remembered, nothing else changes
  }
}
