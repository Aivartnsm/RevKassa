import { describe, expect, it } from 'vitest'
import { feeHistoryByMonth } from './fees'

const levels = [
  { levelId: 1, name: 'Täisliige', history: [{ validFrom: '2026-12', amountCents: 600 }, { validFrom: '2026-09', amountCents: 500 }] },
  { levelId: 2, name: 'Noorliige', history: [{ validFrom: '2026-09', amountCents: 250 }] }
]

describe('feeHistoryByMonth', () => {
  it('groupsByMonthNewestFirst', () => {
    const history = feeHistoryByMonth(levels, '2026-11')

    expect(history.map(row => row.validFrom)).toEqual(['2026-12', '2026-09'])
    expect(history[1].entries).toEqual([
      { levelId: 1, name: 'Täisliige', amountCents: 500 },
      { levelId: 2, name: 'Noorliige', amountCents: 250 }
    ])
  })

  it('laterMonth_isUpcoming', () => {
    const history = feeHistoryByMonth(levels, '2026-11')

    expect(history.map(row => row.isUpcoming)).toEqual([true, false])
  })

  it('noFees_isEmpty', () => {
    expect(feeHistoryByMonth([{ levelId: 1, name: 'Täisliige', history: [] }], '2026-11')).toEqual([])
  })
})
