import { describe, expect, it } from 'vitest'
import { formatDate, formatEuro } from './format'

const NBSP = ' '
const MINUS = '−'

describe('formatEuro', () => {
  it('formatsCents_withCommaAndEuroSign', () => {
    expect(formatEuro(2740)).toBe('27,40' + NBSP + '€')
  })

  it('negativeAmount_hasMinusSign', () => {
    expect(formatEuro(-2740)).toBe(MINUS + '27,40' + NBSP + '€')
  })

  it('zero_isFormattedAsZeroEuros', () => {
    expect(formatEuro(0)).toBe('0,00' + NBSP + '€')
  })

  it('singleCents_keepTwoDecimals', () => {
    expect(formatEuro(5)).toBe('0,05' + NBSP + '€')
    expect(formatEuro(-5)).toBe(MINUS + '0,05' + NBSP + '€')
  })

  it('largeAmount_groupsThousandsWithNonBreakingSpace', () => {
    expect(formatEuro(1234567)).toBe('12' + NBSP + '345,67' + NBSP + '€')
  })
})

describe('formatDate', () => {
  it('calendarDate_defaultStyle_isDayMonthYear', () => {
    expect(formatDate('2026-10-16')).toBe('16.10.2026')
  })

  it('calendarDate_shortStyle_isDayAndShortMonth', () => {
    expect(formatDate('2026-10-16', 'short')).toBe('16. okt')
  })

  it('calendarDate_neverShiftsToNeighbouringDay', () => {
    expect(formatDate('2026-01-01')).toBe('01.01.2026')
    expect(formatDate('2026-12-31')).toBe('31.12.2026')
  })

  it('dateTime_isShownInTallinnTime', () => {
    // 16:30 UTC is 19:30 in Tallinn (summer time, UTC+3)
    expect(formatDate('2026-10-16T16:30:00Z', 'dateTime')).toBe('16.10.2026 19:30')
  })

  it('dateTime_withOffset_isConvertedToTallinnTime', () => {
    // 23:30 UTC on 31 Dec is already 1 Jan in Tallinn (winter time, UTC+2)
    expect(formatDate('2026-12-31T23:30:00Z', 'date')).toBe('01.01.2027')
    expect(formatDate('2026-12-31T23:30:00Z', 'dateTime')).toBe('01.01.2027 01:30')
  })

  it('unknownStyle_throws', () => {
    expect(() => formatDate('2026-10-16', 'long')).toThrow('Unknown date style')
  })
})
