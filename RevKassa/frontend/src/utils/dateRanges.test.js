import { describe, expect, it } from 'vitest'
import { addMonths, currentMonth, isoToTallinnLocal, matchingPreset, presetRange, tallinnLocalToIso, todayInTallinn } from './dateRanges'

// 30.11.2026 10:00 in Tallinn
const now = new Date('2026-11-30T08:00:00Z')

describe('presetRange', () => {
  it('today_andYesterday', () => {
    expect(presetRange('today', now)).toEqual({ from: '2026-11-30', to: '2026-11-30' })
    expect(presetRange('yesterday', now)).toEqual({ from: '2026-11-29', to: '2026-11-29' })
  })

  it('thisMonth_isFirstDayUntilToday', () => {
    expect(presetRange('thisMonth', now)).toEqual({ from: '2026-11-01', to: '2026-11-30' })
  })

  it('lastMonth_isTheWholePreviousMonth', () => {
    expect(presetRange('lastMonth', now)).toEqual({ from: '2026-10-01', to: '2026-10-31' })
  })

  it('lastMonthInJanuary_isDecemberOfLastYear', () => {
    expect(presetRange('lastMonth', new Date('2027-01-15T10:00:00Z'))).toEqual({ from: '2026-12-01', to: '2026-12-31' })
  })

  it('lastMonthInMarch_endsOnTheLastDayOfFebruary', () => {
    expect(presetRange('lastMonth', new Date('2028-03-10T10:00:00Z'))).toEqual({ from: '2028-02-01', to: '2028-02-29' })
  })

  it('yearToDate_startsOnFirstJanuary', () => {
    expect(presetRange('yearToDate', now)).toEqual({ from: '2026-01-01', to: '2026-11-30' })
  })

  it('all_hasNoDates', () => {
    expect(presetRange('all', now)).toEqual({ from: '', to: '' })
  })

  it('justAfterMidnightInTallinn_isAlreadyTheNextDay', () => {
    // 23:30 UTC on 30.11 is 01:30 on 1.12 in Tallinn
    expect(presetRange('today', new Date('2026-11-30T23:30:00Z'))).toEqual({ from: '2026-12-01', to: '2026-12-01' })
  })
})

describe('matchingPreset', () => {
  it('findsThePresetOfTheDates', () => {
    expect(matchingPreset({ from: '2026-11-01', to: '2026-11-30' }, now)).toBe('thisMonth')
    expect(matchingPreset({ from: '', to: '' }, now)).toBe('all')
  })

  it('otherDates_matchNoPreset', () => {
    expect(matchingPreset({ from: '2026-11-03', to: '2026-11-30' }, now)).toBeNull()
  })
})

describe('currentMonth', () => {
  it('isTheTallinnMonth', () => {
    expect(currentMonth(now)).toBe('2026-11')
    // 23:30 UTC on 30.11 is already December in Tallinn
    expect(currentMonth(new Date('2026-11-30T23:30:00Z'))).toBe('2026-12')
  })
})

describe('addMonths', () => {
  it('forwardAcrossTheYear', () => {
    expect(addMonths('2026-11', 1)).toBe('2026-12')
    expect(addMonths('2026-11', 2)).toBe('2027-01')
  })

  it('backAcrossTheYear', () => {
    expect(addMonths('2026-01', -1)).toBe('2025-12')
    expect(addMonths('2026-03', -14)).toBe('2025-01')
  })
})

describe('todayInTallinn', () => {
  it('isTheTallinnDay', () => {
    expect(todayInTallinn(new Date('2026-11-30T23:30:00Z'))).toBe('2026-12-01')
  })
})

describe('tallinnLocalToIso', () => {
  it('winter_isPlusTwo', () => {
    expect(tallinnLocalToIso('2026-12-12T19:00')).toBe('2026-12-12T19:00:00+02:00')
  })

  it('summer_isPlusThree', () => {
    expect(tallinnLocalToIso('2027-07-15T12:30')).toBe('2027-07-15T12:30:00+03:00')
  })
})

describe('isoToTallinnLocal', () => {
  it('showsClubTime_whateverTheOffsetGiven', () => {
    expect(isoToTallinnLocal('2026-12-12T17:00:00Z')).toBe('2026-12-12T19:00')
    expect(isoToTallinnLocal('2027-07-15T12:30:00+03:00')).toBe('2027-07-15T12:30')
  })

  it('roundTrip', () => {
    expect(isoToTallinnLocal(tallinnLocalToIso('2027-03-28T10:00'))).toBe('2027-03-28T10:00')
  })
})
