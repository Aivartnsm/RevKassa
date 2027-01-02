import { describe, expect, it } from 'vitest'
import { formatEuro } from './format'
import { countTotals, differenceClass, reportCountsText, signedCount } from './valve'

const report = { productsCounted: null, productsDiffering: null, cashDifferenceCents: null }

describe('reportCountsText', () => {
  it('saysHowManyDiffered', () => {
    expect(reportCountsText({ ...report, productsCounted: 14, productsDiffering: 2 })).toBe('14 toodet loetud, 2 erinevust')
    expect(reportCountsText({ ...report, productsCounted: 1, productsDiffering: 1 })).toBe('1 toode loetud, 1 erinevus')
    expect(reportCountsText({ ...report, productsCounted: 3, productsDiffering: 0 })).toBe('3 toodet loetud, kõik klappis')
  })

  it('oldReport_hasOnlyTheNumberCounted', () => {
    expect(reportCountsText({ ...report, productsCounted: 3 })).toBe('3 toodet loetud')
  })

  it('addsTheCash', () => {
    expect(reportCountsText({ productsCounted: 3, productsDiffering: 0, cashDifferenceCents: -50 })).toBe('3 toodet loetud, kõik klappis · kassas ' + formatEuro(50) + ' puudu')
    expect(reportCountsText({ ...report, cashDifferenceCents: 0 })).toBe('kassa klappis')
    expect(reportCountsText(report)).toBe('')
  })
})

describe('countTotals', () => {
  it('leavesOutWhatWasNotCounted', () => {
    expect(countTotals([
      { expectedQty: 24, countedQty: 22, difference: -2 },
      { expectedQty: 6, countedQty: 7, difference: 1 },
      { expectedQty: 10, countedQty: null, difference: null }
    ])).toEqual({ expectedQty: 30, countedQty: 29, difference: -1 })
  })
})

describe('difference', () => {
  it('hasASign', () => {
    expect([signedCount(-2), signedCount(0), signedCount(1)]).toEqual(['−2', '0', '+1'])
    expect([differenceClass(-2), differenceClass(0), differenceClass(1), differenceClass(null)])
      .toEqual(['text-debt', 'text-muted', 'text-prepaid', 'text-muted'])
  })
})
