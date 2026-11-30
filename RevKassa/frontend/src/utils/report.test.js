import { describe, expect, it } from 'vitest'
import { reportTotals } from './report'

const saku = { quantity: 5, revenueCents: 1250, costCents: 550, marginCents: 700, unitsWithoutCost: 0 }
const ipa = { quantity: 3, revenueCents: 1350, costCents: 720, marginCents: 630, unitsWithoutCost: 0 }
const noCost = { quantity: 2, revenueCents: 800, costCents: null, marginCents: null, unitsWithoutCost: 2 }

describe('reportTotals', () => {
  it('sumsTheShownRows', () => {
    expect(reportTotals([saku, ipa])).toEqual({
      totalQuantity: 8, totalRevenueCents: 2600, totalCostCents: 1270, totalMarginCents: 1330,
      revenueWithCostCents: 2600, unitsWithoutCost: 0
    })
  })

  it('costAndMargin_onlyOverProductsWithCost', () => {
    const totals = reportTotals([saku, noCost])

    expect(totals.totalQuantity).toBe(7)
    expect(totals.totalRevenueCents).toBe(2050)
    expect(totals.totalCostCents).toBe(550)
    expect(totals.revenueWithCostCents).toBe(1250)
    expect(totals.unitsWithoutCost).toBe(2)
  })

  it('noRows_isAllZero', () => {
    expect(reportTotals([]).totalRevenueCents).toBe(0)
  })
})
