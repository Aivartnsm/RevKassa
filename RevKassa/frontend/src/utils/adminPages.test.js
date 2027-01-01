import { describe, expect, it } from 'vitest'
import { ADMIN_PAGE_GROUPS, pageNames, toPageLevels, toPermissions } from './adminPages'

describe('adminPages', () => {
  it('everyPageOfTheBackendOnce', () => {
    const pages = ADMIN_PAGE_GROUPS.flatMap(group => group.pages).map(({ page }) => page)

    expect(pages).toEqual(['DASHBOARD', 'PAYMENTS', 'CLAIMS', 'RECEIPTS', 'DEBTS', 'MONTHLY_INCOME', 'CASH', 'INVOICES', 'FEES', 'REPORTS', 'PRODUCTS', 'DELIVERY',
      'STOCKTAKE', 'VALVE', 'IMAGE_LIBRARY', 'EVENTS', 'MEMBERS', 'LOGS', 'DEVICES'])
  })

  it('toPageLevels_pagesLeftOutAreClosed', () => {
    const levels = toPageLevels([{ page: 'CASH', level: 'EDIT' }])

    expect(levels.CASH).toBe('EDIT')
    expect(levels.PAYMENTS).toBe('')
    expect(Object.keys(levels)).toHaveLength(19)
  })

  it('toPermissions_closedPagesAreNotSent', () => {
    const levels = { ...toPageLevels([]), LOGS: 'VIEW', CASH: 'EDIT' }

    expect(toPermissions(levels)).toEqual([{ page: 'CASH', level: 'EDIT' }, { page: 'LOGS', level: 'VIEW' }])
  })

  it('pageNames_ofOneLevelInMenuOrder', () => {
    const permissions = [{ page: 'LOGS', level: 'VIEW' }, { page: 'CASH', level: 'EDIT' }, { page: 'PAYMENTS', level: 'EDIT' }]

    expect(pageNames(permissions, 'EDIT')).toBe('Maksed, Kassa')
    expect(pageNames(permissions, 'VIEW')).toBe('Logid')
    expect(pageNames([], 'VIEW')).toBe('')
  })
})
