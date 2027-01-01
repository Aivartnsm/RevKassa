import { describe, expect, it } from 'vitest'
import {
  findDuplicates, findReceiptProblem, monthsToCheck, payerName, receiptFormAfterAdding, receiptFormFor, receiptParams, receiptRequest, sourceNames
} from './receipts'

const FORM = {
  memberIds: [3], isPayerUnknown: false, amount: '15', description: ' liikmemaks ', receiptDate: '2026-12-30', source: 'Swed Tartu', transactionType: ' ', note: ' '
}

describe('findReceiptProblem', () => {
  it('rightForm_alsoAPaymentBack_hasNone', () => {
    expect(findReceiptProblem(FORM)).toBeNull()
    expect(findReceiptProblem({ ...FORM, amount: '-5,50', description: '', source: '' })).toBeNull()
  })

  it('noMember_onlyWhenThePayerIsMarkedUnknown', () => {
    expect(findReceiptProblem({ ...FORM, memberIds: [] }).field).toBe('members')
    expect(findReceiptProblem({ ...FORM, memberIds: [], isPayerUnknown: true })).toBeNull()
  })

  it.each([['amount', { amount: 'x' }], ['amount', { amount: '-100000,01' }], ['receiptDate', { receiptDate: '' }],
    ['receiptDate', { receiptDate: '0026-12-30' }]])('mistakeIn_%s', (field, change) => {
    expect(findReceiptProblem({ ...FORM, ...change }).field).toBe(field)
  })
})

describe('form and request', () => {
  it('savedReceipt_comesBackUnchanged', () => {
    const receipt = { memberId: null, amountCents: -550, description: null, receiptDate: '2026-01-02', source: 'Vana', transactionType: 'MK', note: 'Üle vaadatud' }
    expect(receiptRequest(receiptFormFor({ ...receipt, cityId: 1 }))).toEqual(receipt)
  })

  it('textsAreTrimmed_emptyIsNull', () => {
    expect(receiptRequest(FORM)).toEqual({
      memberId: 3, amountCents: 1500, description: 'liikmemaks', receiptDate: '2026-12-30', source: 'Swed Tartu', transactionType: null, note: null
    })
  })

  it('afterAdding_onlyTheDateAndSourceStay', () => {
    expect(receiptFormAfterAdding({ ...FORM, isPayerUnknown: true, memberIds: [] })).toEqual({
      memberIds: [], isPayerUnknown: false, amount: '', description: '', receiptDate: '2026-12-30', source: 'Swed Tartu', transactionType: '', note: ''
    })
  })
})

describe('duplicates', () => {
  const receipt = (amountCents, receiptDate) => ({ amountCents, receiptDate })
  const request = { amountCents: 1500, receiptDate: '2026-12-30' }

  it('sameAmountUpToSevenDaysEitherWay', () => {
    const near = [receipt(1500, '2026-12-23'), receipt(1500, '2026-12-30'), receipt(1500, '2027-01-06')]
    const far = [receipt(1500, '2026-12-22'), receipt(1500, '2027-01-07'), receipt(1501, '2026-12-30'), receipt(-1500, '2026-12-30')]
    expect(findDuplicates([...near, ...far], request)).toEqual(near)
  })

  it('monthsToCheck_overTheTurnOfTheMonth', () => {
    expect(monthsToCheck('2026-12-30')).toEqual(['2026-12', '2027-01'])
    expect(monthsToCheck('2026-12-15')).toEqual(['2026-12'])
  })
})

describe('list', () => {
  it('receiptParams_unknownPayerIsItsOwnFilter', () => {
    const none = { payer: '', month: '', status: '', source: '', search: '', sort: '', descending: false }
    expect(receiptParams(none)).toEqual({})
    expect(receiptParams({ ...none, payer: 'UNKNOWN' })).toEqual({ unknownPayerOnly: true })
    expect(receiptParams({ ...none, payer: 4, month: '2026-12', sort: 'UNUSED' }))
      .toEqual({ memberId: 4, month: '2026-12', sort: 'UNUSED', descending: false })
  })

  it('payerName_registerNameFirst', () => {
    expect(payerName({ registerName: 'Kuusk, Karl', memberName: 'Karl' })).toBe('Kuusk, Karl')
    expect(payerName({ registerName: null, memberName: null })).toBe('Maksja teadmata')
  })

  it('sourceNames_activeOnesAndTheReceiptsOwn', () => {
    const sources = [{ name: 'Swed Tartu', active: true }, { name: 'SEB', active: false }]
    expect(sourceNames(sources, '')).toEqual(['Swed Tartu'])
    expect(sourceNames(sources, 'SEB')).toEqual(['Swed Tartu', 'SEB'])
  })
})
