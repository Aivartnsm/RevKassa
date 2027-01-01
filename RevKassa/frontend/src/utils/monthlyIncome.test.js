import { describe, expect, it } from 'vitest'
import { chartBars, claimMonthText, filtersFromQuery, incomeParams, monthOptions, queryFromFilters, shareText } from './monthlyIncome'

describe('choices in the address', () => {
  it('comeBackTheSame', () => {
    const filters = { month: '2026-12', source: 'SWED_TARTU', withoutBar: true }
    expect(filtersFromQuery(queryFromFilters(filters))).toEqual(filters)
  })

  it('nothingChosen_leavesTheAddressClean', () => {
    const none = { month: '', source: '', withoutBar: false }
    expect(filtersFromQuery({})).toEqual(none)
    expect(queryFromFilters(none)).toEqual({})
    expect(incomeParams(none)).toEqual({})
  })

  it('unknownValues_countAsNotChosen', () => {
    expect(filtersFromQuery({ month: '2026-13', source: 'toString', withoutBar: 'x' })).toEqual({ month: '', source: '', withoutBar: false })
    expect(filtersFromQuery({ month: ['2026-11', '2026-12'], source: ['OTHER', 'OTHER'] }).source).toBe('')
  })

  it('params_areWhatTheServerTakes', () => {
    expect(incomeParams({ month: '2026-12', source: 'OTHER', withoutBar: true })).toEqual({ month: '2026-12', source: 'OTHER', withoutBar: true })
  })
})

describe('monthOptions', () => {
  it('chosenMonthWithoutAnything_isPutInItsPlace', () => {
    expect(monthOptions(['2026-12', '2026-10'], '2026-11')).toEqual(['2026-12', '2026-11', '2026-10'])
    expect(monthOptions(['2026-12'], '2026-12')).toEqual(['2026-12'])
  })
})

describe('chartBars', () => {
  it('tenLargest_widthAgainstTheLargest', () => {
    const names = Array.from({ length: 12 }, (_, index) => ({ description: 'n' + index, settledCents: (index + 1) * 100 }))
    const bars = chartBars(names)
    expect(bars).toHaveLength(10)
    expect(bars[0]).toMatchObject({ description: 'n11', width: 100 })
    expect(bars[5].width).toBeCloseTo(58.33, 1)
  })

  it('zeroAndMinus_haveNoBar', () => {
    expect(chartBars([{ settledCents: 0 }, { settledCents: -500 }])).toEqual([])
  })
})

describe('texts', () => {
  it('share_hasOneDecimal', () => {
    expect(shareText(0.25).replace(/\s/g, '')).toBe('25,0%')
    expect(shareText(0).replace(/\s/g, '')).toBe('0,0%')
  })

  it('claimMonth_isMonthThenYear', () => {
    expect(claimMonthText('2026-12')).toBe('12-2026')
  })
})
