import { describe, expect, it } from 'vitest'
import { formatAttemptsLeft, formatLockDuration, formatTimeLeft, getRetryAfterSeconds } from './lockout'

describe('formatAttemptsLeft', () => {
  it('oneAttempt_isSingular', () => {
    expect(formatAttemptsLeft(1)).toBe('Veel 1 katse enne lukustust.')
  })

  it('severalAttempts_arePlural', () => {
    expect(formatAttemptsLeft(4)).toBe('Veel 4 katset enne lukustust.')
  })
})

describe('formatTimeLeft', () => {
  it('underAMinute_showsZeroMinutesAndTwoDigitSeconds', () => {
    expect(formatTimeLeft(42)).toBe('0:42')
  })

  it('minutes_haveTwoDigitSeconds', () => {
    expect(formatTimeLeft(545)).toBe('9:05')
  })

  it('anHourOrMore_showsHoursAndMinutes', () => {
    expect(formatTimeLeft(3900)).toBe('1 h 05 min')
  })

  it('almostADay_showsHoursAndMinutes', () => {
    expect(formatTimeLeft(86399)).toBe('23 h 59 min')
  })
})

describe('formatLockDuration', () => {
  it('serverLockoutLevels_haveEstonianDurations', () => {
    expect([60, 300, 600, 1800, 3600, 86400].map(formatLockDuration))
      .toEqual(['1 minutiks', '5 minutiks', '10 minutiks', '30 minutiks', '1 tunniks', '1 päevaks'])
  })
})

describe('getRetryAfterSeconds', () => {
  it('header_isReadAsSeconds', () => {
    expect(getRetryAfterSeconds({ response: { headers: { 'retry-after': '60' } } })).toBe(60)
  })

  it('missingHeader_isZero', () => {
    expect(getRetryAfterSeconds({ response: { headers: {} } })).toBe(0)
  })
})
