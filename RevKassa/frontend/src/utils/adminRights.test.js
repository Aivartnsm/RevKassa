import { beforeEach, describe, expect, it, vi } from 'vitest'
import { getAdminCityId } from './adminCity'
import {
  canEdit, canManageMember, canOpenRoute, canView, firstAllowedRouteName, hasAdminRights
} from './adminRights'
import { getSession } from './session'

vi.mock('./session', () => ({
  getSession: vi.fn(),
  isAdminSession: session => session !== null && session.role === 'ADMIN'
}))
vi.mock('./adminCity', () => ({ getAdminCityId: vi.fn() }))

const TALLINN = 1
const TARTU = 2

// Tallinn: edits payments, views logs. Tartu: views payments.
const session = {
  role: 'MEMBER',
  permissions: [
    { page: 'LOGS', level: 'VIEW', allCities: false, cityIds: [TALLINN] },
    { page: 'PAYMENTS', level: 'VIEW', allCities: false, cityIds: [TALLINN, TARTU] },
    { page: 'PAYMENTS', level: 'EDIT', allCities: false, cityIds: [TALLINN] }
  ]
}

beforeEach(() => {
  getSession.mockReturnValue(session)
  getAdminCityId.mockReturnValue(TALLINN)
})

describe('canView and canEdit', () => {
  it('rightInChosenCity_allowed', () => {
    expect(canView('PAYMENTS')).toBe(true)
    expect(canEdit('PAYMENTS')).toBe(true)
  })

  it('viewOnly_cannotEdit', () => {
    expect(canView('LOGS')).toBe(true)
    expect(canEdit('LOGS')).toBe(false)
  })

  it('editInAnotherCityOnly_cannotEditInChosenCity', () => {
    getAdminCityId.mockReturnValue(TARTU)

    expect(canView('PAYMENTS')).toBe(true)
    expect(canEdit('PAYMENTS')).toBe(false)
    expect(canEdit('PAYMENTS', TALLINN)).toBe(true)
    expect(canView('LOGS')).toBe(false)
  })

  it('noSession_nothingAllowed', () => {
    getSession.mockReturnValue(null)

    expect(canView('PAYMENTS')).toBe(false)
  })
})

describe('hasAdminRights', () => {
  it('anyPermission_true', () => {
    expect(hasAdminRights(session)).toBe(true)
  })

  it('noPermissionsOrSession_false', () => {
    expect(hasAdminRights({ role: 'ADMIN', permissions: [] })).toBe(false)
    expect(hasAdminRights({ role: 'MEMBER' })).toBe(false)
    expect(hasAdminRights(null)).toBe(false)
  })
})

describe('canOpenRoute', () => {
  it('pageOfARole_byItsPermission', () => {
    expect(canOpenRoute({ admin: true, page: 'PAYMENTS' })).toBe(true)
    expect(canOpenRoute({ admin: true, page: 'CASH' })).toBe(false)
  })

  it('adminOnlyPage_onlyForAdmin', () => {
    expect(canOpenRoute({ admin: true, adminOnly: true })).toBe(false)

    getSession.mockReturnValue({ ...session, role: 'ADMIN' })

    expect(canOpenRoute({ admin: true, adminOnly: true })).toBe(true)
  })
})

describe('firstAllowedRouteName', () => {
  it('severalPages_firstInMenuOrder', () => {
    expect(firstAllowedRouteName()).toBe('admin-payments')
  })

  it('noRights_null', () => {
    getSession.mockReturnValue({ role: 'MEMBER', permissions: [] })

    expect(firstAllowedRouteName()).toBeNull()
  })
})

describe('canManageMember', () => {
  const plainMember = { role: 'MEMBER', roles: [] }
  const memberWithRole = { role: 'MEMBER', roles: [{ roleId: 3, name: 'Kassapidaja' }] }
  const membersEditor = { role: 'MEMBER', permissions: [{ page: 'MEMBERS', level: 'EDIT', cityIds: [TALLINN] }] }

  it('membersEditor_onlyMembersWithoutAdminRights', () => {
    getSession.mockReturnValue(membersEditor)

    expect(canManageMember(plainMember)).toBe(true)
    expect(canManageMember(memberWithRole)).toBe(false)
    expect(canManageMember({ role: 'ADMIN', roles: [] })).toBe(false)
  })

  it('admin_everyone', () => {
    getSession.mockReturnValue({ ...membersEditor, role: 'ADMIN' })

    expect(canManageMember(memberWithRole)).toBe(true)
  })

  it('noEditRight_nobody', () => {
    expect(canManageMember(plainMember)).toBe(false)
  })
})
