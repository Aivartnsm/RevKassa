import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  ADMIN_CITY_CHANGED_EVENT, defaultActiveCityId, getAdminCityId, getAdminCityIds, seesAllCities, selectAdminCity, withAdminCity
} from './adminCity'
import { getSession } from './session'

vi.mock('./session', () => ({ getSession: vi.fn() }))

const TALLINN = 1
const TARTU = 2
const PARNU = 3

function createMemoryStorage() {
  const items = new Map()
  return {
    getItem: key => (items.has(key) ? items.get(key) : null),
    setItem: (key, value) => items.set(key, String(value)),
    clear: () => items.clear()
  }
}

function sessionWith(cityIds, homeCityId = TALLINN) {
  return {
    homeCityId: homeCityId,
    permissions: cityIds.length === 0 ? [] : [{ page: 'LOGS', level: 'VIEW', allCities: false, cityIds: cityIds }]
  }
}

beforeEach(() => {
  vi.stubGlobal('sessionStorage', createMemoryStorage())
  vi.stubGlobal('localStorage', createMemoryStorage())
  vi.stubGlobal('window', new EventTarget())
  getSession.mockReturnValue(sessionWith([TALLINN, TARTU]))
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('getAdminCityIds', () => {
  it('severalPermissions_eachCityOnce', () => {
    const session = { permissions: [{ cityIds: [TALLINN, TARTU] }, { cityIds: [TARTU, PARNU] }] }

    expect(getAdminCityIds(session)).toEqual([TALLINN, TARTU, PARNU])
  })

  it('noSessionOrNoPermissions_empty', () => {
    expect(getAdminCityIds(null)).toEqual([])
    expect(getAdminCityIds({})).toEqual([])
  })
})

describe('getAdminCityId', () => {
  it('nothingChosen_homeCity', () => {
    getSession.mockReturnValue(sessionWith([TALLINN, TARTU], TARTU))

    expect(getAdminCityId()).toBe(TARTU)
  })

  it('noRightInHomeCity_firstAllowedCity', () => {
    getSession.mockReturnValue(sessionWith([TARTU, PARNU], TALLINN))

    expect(getAdminCityId()).toBe(TARTU)
  })

  it('noAdminRights_null', () => {
    getSession.mockReturnValue(sessionWith([]))

    expect(getAdminCityId()).toBeNull()
  })

  it('newLogin_lastChosenCityIsRemembered', () => {
    selectAdminCity(TARTU)
    sessionStorage.clear()

    expect(getAdminCityId()).toBe(TARTU)
  })

  it('chosenInAnotherTab_thisTabKeepsItsCity', () => {
    expect(getAdminCityId()).toBe(TALLINN)

    const thisTab = sessionStorage
    vi.stubGlobal('sessionStorage', createMemoryStorage())
    selectAdminCity(TARTU)
    vi.stubGlobal('sessionStorage', thisTab)

    expect(getAdminCityId()).toBe(TALLINN)
  })

  it('rightInChosenCityLost_fallsBackToAllowedCity', () => {
    selectAdminCity(TARTU)
    getSession.mockReturnValue(sessionWith([TALLINN]))

    expect(getAdminCityId()).toBe(TALLINN)
  })

  it('localStorageBlocked_homeCity', () => {
    const blocked = () => {
      throw new Error('blocked')
    }
    vi.stubGlobal('localStorage', { getItem: blocked, setItem: blocked })

    expect(getAdminCityId()).toBe(TALLINN)
    selectAdminCity(TARTU)
    expect(getAdminCityId()).toBe(TARTU)
  })
})

describe('selectAdminCity', () => {
  it('tellsListenersTheCityChanged', () => {
    const listener = vi.fn()
    window.addEventListener(ADMIN_CITY_CHANGED_EVENT, listener)

    selectAdminCity(TARTU)

    expect(listener).toHaveBeenCalledOnce()
  })
})

describe('withAdminCity', () => {
  it('addsTheChosenCityToTheOtherParameters', () => {
    selectAdminCity(TARTU)

    expect(withAdminCity({ page: 2 })).toEqual({ cityId: TARTU, page: 2 })
  })
})

describe('seesAllCities', () => {
  it('onlyWithARoleForAllCitiesOnThatPage', () => {
    const session = { permissions: [{ page: 'LOGS', allCities: true }, { page: 'MEMBERS', allCities: false }] }

    expect(seesAllCities(session, 'LOGS')).toBe(true)
    expect(seesAllCities(session, 'MEMBERS')).toBe(false)
    expect(seesAllCities(session, 'CASH')).toBe(false)
    expect(seesAllCities(null, 'LOGS')).toBe(false)
  })
})

describe('defaultActiveCityId', () => {
  const cities = [{ cityId: TALLINN, active: true }, { cityId: TARTU, active: true }, { cityId: PARNU, active: false }]

  it('chosenCityActive_chosenCity', () => {
    selectAdminCity(TARTU)

    expect(defaultActiveCityId(cities)).toBe(TARTU)
  })

  it('chosenCityInactive_firstActiveCity', () => {
    getSession.mockReturnValue(sessionWith([TALLINN, PARNU]))
    selectAdminCity(PARNU)

    expect(defaultActiveCityId(cities)).toBe(TALLINN)
  })

  it('citiesNotLoaded_null', () => {
    expect(defaultActiveCityId([])).toBeNull()
  })
})
