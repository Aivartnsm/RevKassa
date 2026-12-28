import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  getMemberCity, memberBalanceCents, memberBalances, memberCityLabel, selectMemberCity, withCityBalance, withMemberCity
} from './memberCity'
import { getSession } from './session'

vi.mock('./session', () => ({ getSession: vi.fn(), SESSION_CHANGED_EVENT: 'revkassa-session-changed' }))

const TALLINN = { cityId: 1, cityName: 'Tallinn' }
const TARTU = { cityId: 2, cityName: 'Tartu' }
const TARTU_OPTION = { cityId: 2, name: 'Tartu' }

function createMemoryStorage() {
  const items = new Map()
  return {
    getItem: key => (items.has(key) ? items.get(key) : null),
    setItem: (key, value) => items.set(key, String(value)),
    clear: () => items.clear()
  }
}

const phoneSession = {
  memberId: 7, homeCityId: 1, deviceCityId: null, balanceCents: -500, balances: [{ ...TALLINN, balanceCents: -500 }]
}
const tabletInTartu = {
  ...phoneSession, deviceCityId: 2, balanceCents: 0, balances: [{ ...TALLINN, balanceCents: -500 }, { ...TARTU, balanceCents: 0 }]
}

beforeEach(() => {
  vi.stubGlobal('sessionStorage', createMemoryStorage())
  vi.stubGlobal('localStorage', createMemoryStorage())
  vi.stubGlobal('window', new EventTarget())
  getSession.mockReturnValue(phoneSession)
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('getMemberCity', () => {
  it('nothingPicked_homeCityAndNothingSent', () => {
    expect(getMemberCity()).toEqual(TALLINN)
    expect(withMemberCity()).toEqual({})
  })

  it('picked_thatCityIsUsedAndSent', () => {
    selectMemberCity(TARTU_OPTION)

    expect(getMemberCity()).toEqual(TARTU)
    expect(withMemberCity()).toEqual({ cityId: 2 })
  })

  it('backToHomeCity_nothingSent', () => {
    selectMemberCity(TARTU_OPTION)
    selectMemberCity({ cityId: 1, name: 'Tallinn' })

    expect(getMemberCity()).toEqual(TALLINN)
    expect(withMemberCity()).toEqual({})
  })

  it('onTablet_tabletsCityWhateverWasPicked', () => {
    selectMemberCity({ cityId: 3, name: 'Pärnu' })
    getSession.mockReturnValue(tabletInTartu)

    expect(getMemberCity()).toEqual(TARTU)
    expect(withMemberCity()).toEqual({})
  })

  it('nextLogin_sameMemberKeepsThePick', () => {
    selectMemberCity(TARTU_OPTION)
    sessionStorage.clear()

    expect(getMemberCity()).toEqual(TARTU)
  })

  it('nextLogin_anotherMemberStartsInOwnHomeCity', () => {
    selectMemberCity(TARTU_OPTION)
    sessionStorage.clear()
    getSession.mockReturnValue({ ...phoneSession, memberId: 8 })

    expect(getMemberCity()).toEqual(TALLINN)
  })

  it('pickedInAnotherTab_thisTabKeepsItsCity', () => {
    getMemberCity()
    const thisTab = sessionStorage
    vi.stubGlobal('sessionStorage', createMemoryStorage())
    selectMemberCity(TARTU_OPTION)
    vi.stubGlobal('sessionStorage', thisTab)

    expect(getMemberCity()).toEqual(TALLINN)
  })

  it('loggedOut_null', () => {
    getSession.mockReturnValue(null)

    expect(getMemberCity()).toBeNull()
    expect(memberBalances()).toEqual([])
    expect(memberBalanceCents()).toBe(0)
  })
})

describe('balances', () => {
  it('oneCity_noLabel', () => {
    expect(memberBalanceCents()).toBe(-500)
    expect(memberCityLabel()).toBe('')
  })

  it('pickedCityWithoutBalance_isListedWithZero', () => {
    selectMemberCity(TARTU_OPTION)

    expect(memberBalances()).toEqual([{ ...TALLINN, balanceCents: -500 }, { ...TARTU, balanceCents: 0 }])
    expect(memberBalanceCents()).toBe(0)
    expect(memberCityLabel()).toBe('Tartu')
  })
})

describe('withCityBalance', () => {
  it('purchaseInAnotherCity_homeBalanceStays', () => {
    const updated = withCityBalance(phoneSession, TARTU, -250)

    expect(updated.balanceCents).toBe(-500)
    expect(updated.balances).toEqual([{ ...TALLINN, balanceCents: -500 }, { ...TARTU, balanceCents: -250 }])
  })

  it('purchaseInHomeCity_bothFieldsChange', () => {
    const updated = withCityBalance(phoneSession, TALLINN, -750)

    expect(updated.balanceCents).toBe(-750)
    expect(updated.balances).toEqual([{ ...TALLINN, balanceCents: -750 }])
  })

  it('purchaseOnTablet_tabletsCityIsTheSessionBalance', () => {
    const updated = withCityBalance(tabletInTartu, TARTU, -250)

    expect(updated.balanceCents).toBe(-250)
    expect(updated.balances[0].balanceCents).toBe(-500)
  })
})
