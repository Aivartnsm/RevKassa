import { describe, expect, it } from 'vitest'
import { duesReasonText, duesSummary, duesTotalCents } from './dues'

const rowsOf = (...amounts) => amounts.map(amountCents => ({ amountCents }))
const plainSpaces = text => text.replace(/\u00a0/g, ' ')

describe('duesSummary', () => {
  it('countsPerAmount_smallestFirst_withoutZeroCents', () => {
    expect(plainSpaces(duesSummary(rowsOf(3000, 1500, 1500)))).toBe('2 × 15 €, 1 × 30 €')
  })

  it('keepsRealCents', () => {
    expect(plainSpaces(duesSummary(rowsOf(1550)))).toBe('1 × 15,50 €')
  })

  it('noRows_isEmpty', () => {
    expect(duesSummary([])).toBe('')
  })
})

describe('duesTotalCents', () => {
  it('addsUp', () => {
    expect(duesTotalCents(rowsOf(3000, 1500))).toBe(4500)
  })
})

describe('duesReasonText', () => {
  it('namesTheReason', () => {
    expect(duesReasonText({ reason: 'DISCIPLINED', exemptUntil: null })).toBe('Juhtsitud')
    expect(duesReasonText({ reason: 'EXEMPT', exemptUntil: '2026-12-31' })).toBe('Vabastatud kuni 31.12.2026')
    expect(duesReasonText({ reason: 'EXEMPT', exemptUntil: '9999-12-31' })).toBe('Vabastatud tähtajatult')
  })
})
