import { describe, expect, it } from 'vitest'
import {
  claimColumns, claimFormFor, claimParams, claimRequest, findClaimProblem, formAfterAdding, isOverdue, nextSort, receiptDateProblem, statusesOf,
  withClaimDate
} from './claims'

const FORM = { memberIds: [1, 2], amount: '15', description: ' Kommers ', claimDate: '2026-12-30', dueDate: '2027-01-20', source: '', transactionType: ' ', note: ' ' }

describe('due date', () => {
  it('newClaim_isDueIn21Days', () => {
    expect(claimFormFor(null, '2026-12-30').dueDate).toBe('2027-01-20')
  })

  it('followsTheDateUntilChanged', () => {
    expect(withClaimDate(FORM, '2027-02-01').dueDate).toBe('2027-02-22')
    expect(withClaimDate({ ...FORM, dueDate: '2027-03-01' }, '2027-02-01').dueDate).toBe('2027-03-01')
  })

  it('emptiedDate_comesBackWithTheNextOne', () => {
    const emptied = withClaimDate(FORM, '')
    expect(emptied.dueDate).toBe('')
    expect(withClaimDate(emptied, '2027-02-01').dueDate).toBe('2027-02-22')
  })
})

describe('receiptDateProblem', () => {
  it('takesTodayAndEarlier', () => {
    expect(receiptDateProblem('2027-01-01', '2027-01-01')).toBe('')
    expect(receiptDateProblem('2026-12-20', '2027-01-01')).toBe('')
  })

  it('refusesEmptyFutureAndMistypedYears', () => {
    expect(receiptDateProblem('', '2027-01-01')).toBe('Kontrolli laekumise kuupäeva.')
    expect(receiptDateProblem('0202-12-20', '2027-01-01')).toBe('Kontrolli laekumise kuupäeva.')
    expect(receiptDateProblem('2027-01-02', '2027-01-01')).toBe('Laekumise kuupäev ei saa olla tulevikus.')
  })
})

describe('findClaimProblem', () => {
  it('rightForm_hasNone', () => {
    expect(findClaimProblem(FORM)).toBeNull()
  })

  it('zeroAndMinus_areAllowed', () => {
    expect(findClaimProblem({ ...FORM, amount: '0' })).toBeNull()
    expect(findClaimProblem({ ...FORM, amount: '-5,50' })).toBeNull()
  })

  it.each([
    ['members', { memberIds: [] }],
    ['members', { memberIds: Array.from({ length: 201 }, (_, index) => index + 1) }],
    ['amount', { amount: '' }],
    ['amount', { amount: '100000,01' }],
    ['description', { description: '  ' }],
    ['claimDate', { claimDate: '' }],
    ['claimDate', { claimDate: '0026-01-01' }],
    ['dueDate', { dueDate: '2206-01-01' }]
  ])('mistakeIn_%s', (field, change) => {
    expect(findClaimProblem({ ...FORM, ...change }).field).toBe(field)
  })
})

describe('claimRequest', () => {
  it('textsAreTrimmed_emptyIsNull', () => {
    expect(claimRequest({ ...FORM, amount: '−5,50', dueDate: '' }, 2)).toEqual({
      memberId: 2, amountCents: -550, description: 'Kommers', claimDate: '2026-12-30', dueDate: null, source: null, transactionType: null, note: null
    })
  })

  it('savedClaim_comesBackUnchanged', () => {
    const claim = { memberId: 3, amountCents: -550, description: 'Parandus', claimDate: '2026-01-02', dueDate: '2026-01-05', source: 'käsitsi', transactionType: '01-2026', note: null }
    expect(claimRequest(claimFormFor({ ...claim, cityId: 1 }), 3)).toEqual(claim)
  })

  it('afterAdding_dateAndDescriptionStay', () => {
    expect(formAfterAdding(FORM)).toMatchObject({ memberIds: [], amount: '', description: ' Kommers ', claimDate: '2026-12-30' })
  })
})

describe('list', () => {
  it('claimParams_leavesOutEmptyFilters', () => {
    expect(claimParams({ view: 'ALL', memberId: '', month: '2026-1', status: '', source: '', search: '', sort: '', descending: false }))
      .toEqual({ view: 'ALL' })
    expect(claimParams({ view: 'OPEN', memberId: 4, month: '2026-12', status: 'OPEN', source: 'a', search: 'b', sort: 'AMOUNT', descending: true }))
      .toEqual({ view: 'OPEN', memberId: 4, month: '2026-12', status: 'OPEN', source: 'a', search: 'b', sort: 'AMOUNT', descending: true })
  })

  it('nextSort_upDownOff', () => {
    const up = nextSort({ sort: '', descending: false }, 'AMOUNT')
    const down = nextSort(up, 'AMOUNT')
    expect([up, down, nextSort(down, 'AMOUNT')]).toEqual([
      { sort: 'AMOUNT', descending: false }, { sort: 'AMOUNT', descending: true }, { sort: '', descending: false }
    ])
    expect(nextSort(down, 'MEMBER')).toEqual({ sort: 'MEMBER', descending: false })
  })

  it('isOverdue_fromTheDayAfterTheDueDateWhileSomethingIsLeft', () => {
    expect(isOverdue({ remainingCents: 1, dueDate: '2026-12-29' }, '2026-12-30')).toBe(true)
    expect(isOverdue({ remainingCents: 1, dueDate: '2026-12-30' }, '2026-12-30')).toBe(false)
    expect(isOverdue({ remainingCents: 0, dueDate: '2026-12-29' }, '2026-12-30')).toBe(false)
  })

  it('viewsHaveTheSheetsColumns', () => {
    expect(claimColumns('SETTLED').map(column => column.label))
      .toEqual(['Mis', 'Tunnus', 'Liige', 'Kuupäev', 'Summa', 'Tasutud', 'Tasumise kuu'])
    expect(statusesOf('SETTLED')).toEqual([])
    expect(statusesOf('OPEN')).not.toContain('SETTLED')
  })
})
