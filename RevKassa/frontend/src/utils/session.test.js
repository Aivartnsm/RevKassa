import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import AuthService from '@/api-services/AuthService'
import NavigationService from '@/navigation/NavigationService'
import { stop as stopIdleTimer } from '@/utils/idleLogout'
import { getSession, idleMinutesFor, isAdminSession, isValveAllowed, logout, saveSession, setNotice, takeNotice } from './session'

vi.mock('@/api-services/AuthService', () => ({ default: { logout: vi.fn() } }))
vi.mock('@/navigation/NavigationService', () => ({ default: { navigateToLogin: vi.fn() } }))
vi.mock('@/utils/idleLogout', () => ({ stop: vi.fn() }))

// Tests run in Node: a small in-memory sessionStorage and a window that can dispatch events
function createMemoryStorage() {
  const items = new Map()
  return {
    getItem: key => (items.has(key) ? items.get(key) : null),
    setItem: (key, value) => items.set(key, String(value)),
    removeItem: key => items.delete(key),
    clear: () => items.clear(),
    get length() {
      return items.size
    }
  }
}

const memberSession = { memberId: 7, displayName: 'Mari Tamm', role: 'MEMBER', balanceCents: -1250, loginMethod: 'PIN' }

beforeEach(() => {
  vi.stubGlobal('sessionStorage', createMemoryStorage())
  vi.stubGlobal('window', new EventTarget())
  vi.clearAllMocks()
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('saveSession and getSession', () => {
  it('noSession_returnsNull', () => {
    expect(getSession()).toBeNull()
  })

  it('savedSession_isReadBack', () => {
    saveSession(memberSession)

    expect(getSession()).toEqual(memberSession)
  })

  it('saveSession_tellsListenersTheSessionChanged', () => {
    const listener = vi.fn()
    window.addEventListener('revkassa-session-changed', listener)

    saveSession(memberSession)

    expect(listener).toHaveBeenCalledOnce()
  })
})

describe('isAdminSession', () => {
  it('adminWithPassword_isAdminSession', () => {
    expect(isAdminSession({ ...memberSession, role: 'ADMIN', loginMethod: 'PASSWORD' })).toBe(true)
  })

  it('adminWithPin_isNotAdminSession', () => {
    expect(isAdminSession({ ...memberSession, role: 'ADMIN', loginMethod: 'PIN' })).toBe(false)
  })

  it('memberWithPassword_isNotAdminSession', () => {
    expect(isAdminSession({ ...memberSession, role: 'MEMBER', loginMethod: 'PASSWORD' })).toBe(false)
  })

  it('noSession_isNotAdminSession', () => {
    expect(isAdminSession(null)).toBe(false)
  })
})

describe('idleMinutesFor', () => {
  it('pinLogin_isOneMinute', () => {
    expect(idleMinutesFor({ ...memberSession, loginMethod: 'PIN' })).toBe(1)
  })

  it('passwordLogin_isThirtyMinutes', () => {
    expect(idleMinutesFor({ ...memberSession, loginMethod: 'PASSWORD' })).toBe(30)
  })

  it('pinLogin_onTheValvePage_isThirtyMinutes', () => {
    expect(idleMinutesFor({ ...memberSession, loginMethod: 'PIN' }, { meta: { valve: true, member: true } })).toBe(30)
  })

  it('pinLogin_onAnotherPage_isOneMinute', () => {
    expect(idleMinutesFor({ ...memberSession, loginMethod: 'PIN' }, { meta: { member: true } })).toBe(1)
  })
})

describe('isValveAllowed', () => {
  it('followsTheSessionFlag', () => {
    expect(isValveAllowed({ ...memberSession, valveAllowed: true })).toBe(true)
    expect(isValveAllowed({ ...memberSession, valveAllowed: false })).toBe(false)
    expect(isValveAllowed(null)).toBe(false)
  })
})

describe('setNotice and takeNotice', () => {
  it('notice_isReturnedOnlyOnce', () => {
    setNotice('Admini lehtedele logi sisse parooliga.')

    expect(takeNotice()).toBe('Admini lehtedele logi sisse parooliga.')
    expect(takeNotice()).toBeNull()
  })
})

describe('logout', () => {
  function fillPreviousMembersData() {
    saveSession(memberSession)
    sessionStorage.setItem('revkassa.basket', '{"3":2}')
  }

  it('successfulLogout_clearsSessionStorageAndGoesToLogin', async () => {
    AuthService.logout.mockResolvedValue({ status: 204 })
    fillPreviousMembersData()

    await logout()

    expect(AuthService.logout).toHaveBeenCalledOnce()
    expect(sessionStorage.length).toBe(0)
    expect(NavigationService.navigateToLogin).toHaveBeenCalledOnce()
  })

  it('failedLogoutRequest_stillClearsSessionStorageAndGoesToLogin', async () => {
    AuthService.logout.mockRejectedValue(new Error('Network Error'))
    fillPreviousMembersData()

    await logout()

    expect(sessionStorage.length).toBe(0)
    expect(getSession()).toBeNull()
    expect(NavigationService.navigateToLogin).toHaveBeenCalledOnce()
  })

  it('logout_stopsTheIdleTimer', async () => {
    AuthService.logout.mockResolvedValue({ status: 204 })

    await logout()

    expect(stopIdleTimer).toHaveBeenCalledOnce()
  })

  it('logout_tellsListenersTheSessionChanged', async () => {
    AuthService.logout.mockResolvedValue({ status: 204 })
    fillPreviousMembersData()
    const listener = vi.fn()
    window.addEventListener('revkassa-session-changed', listener)

    await logout()

    expect(listener).toHaveBeenCalledOnce()
  })
})
