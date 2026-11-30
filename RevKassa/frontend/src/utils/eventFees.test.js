import { describe, expect, it } from 'vitest'
import { feeInPeriod, periodOn } from './eventFees'

const fromStart = { validFrom: null, fees: [{ levelId: 1, amountCents: 2000 }, { levelId: 2, amountCents: 1000 }] }
const fromDecember = { validFrom: '2026-12-01', fees: [{ levelId: 1, amountCents: 2500 }, { levelId: 2, amountCents: 1500 }] }

describe('periodOn', () => {
  it('beforeTheFirstDate_isThePeriodWithoutDate', () => {
    expect(periodOn([fromStart, fromDecember], '2026-11-30')).toBe(fromStart)
  })

  it('onTheDateItStarts_isThatPeriod', () => {
    expect(periodOn([fromStart, fromDecember], '2026-12-01')).toBe(fromDecember)
  })

  it('onlyDatedPeriodsNotStarted_isNull', () => {
    expect(periodOn([fromDecember], '2026-11-30')).toBeNull()
  })

  it('latestStartedWins_inAnyOrder', () => {
    const fromJanuary = { validFrom: '2027-01-01', fees: [] }
    expect(periodOn([fromJanuary, fromStart, fromDecember], '2027-02-01')).toBe(fromJanuary)
  })
})

describe('feeInPeriod', () => {
  it('levelFee', () => {
    expect(feeInPeriod(fromDecember, 2)).toBe(1500)
  })

  it('missingLevelOrPeriod_isFree', () => {
    expect(feeInPeriod(fromDecember, 9)).toBe(0)
    expect(feeInPeriod(null, 1)).toBe(0)
  })
})
