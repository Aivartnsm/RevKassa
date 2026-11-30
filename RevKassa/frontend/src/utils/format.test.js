import { describe, expect, it } from 'vitest'
import { centsToEuroInput, formatDate, formatEuro, formatIban, formatMonth, plural, parseEuroInput, parseSignedEuroInput, parseWholeNumberInput } from './format'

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

describe('parseEuroInput', () => {
  it('commaOrDot_isReadAsDecimalSeparator', () => {
    expect(parseEuroInput('2,50')).toBe(250)
    expect(parseEuroInput('2.50')).toBe(250)
  })

  it('oneDecimalOrNone_isFilledWithZeros', () => {
    expect(parseEuroInput('2,5')).toBe(250)
    expect(parseEuroInput('2')).toBe(200)
    expect(parseEuroInput('0')).toBe(0)
  })

  it('spacesAndEuroSign_areIgnored', () => {
    expect(parseEuroInput(' 12,05 € ')).toBe(1205)
  })

  it('invalidText_isNull', () => {
    for (const text of ['', ' ', '-1', '2,505', 'abc', '1 000', '2,', ',5']) {
      expect(parseEuroInput(text)).toBeNull()
    }
  })
})

describe('centsToEuroInput', () => {
  it('cents_becomeCommaDecimal', () => {
    expect(centsToEuroInput(250)).toBe('2,50')
    expect(centsToEuroInput(5)).toBe('0,05')
  })

  it('missingAmount_isEmpty', () => {
    expect(centsToEuroInput(null)).toBe('')
    expect(centsToEuroInput(undefined)).toBe('')
  })
})

describe('parseWholeNumberInput', () => {
  it('digits_areANumber', () => {
    expect(parseWholeNumberInput('12')).toBe(12)
    expect(parseWholeNumberInput(' 3 ')).toBe(3)
    expect(parseWholeNumberInput('0')).toBe(0)
  })

  it('anythingElse_isNull', () => {
    for (const text of ['', '-1', '1,5', '1.5', 'abc', '2 0']) {
      expect(parseWholeNumberInput(text)).toBeNull()
    }
  })
})

describe('formatIban', () => {
  it('groupsByFour', () => {
    expect(formatIban('EE382200221020145685')).toBe('EE38 2200 2210 2014 5685')
  })

  it('spacesAndLowerCase_areNormalised', () => {
    expect(formatIban('ee38 2200221020145685')).toBe('EE38 2200 2210 2014 5685')
  })

  it('missingIban_isEmpty', () => {
    expect(formatIban(null)).toBe('')
  })
})

describe('parseSignedEuroInput', () => {
  it('minusOrMinusSign_makesItNegative', () => {
    expect(parseSignedEuroInput('-5,00')).toBe(-500)
    expect(parseSignedEuroInput('−2,5')).toBe(-250)
  })

  it('withoutSign_isPositive', () => {
    expect(parseSignedEuroInput('5')).toBe(500)
  })

  it('invalid_isNull', () => {
    for (const text of ['', '-', '--5', '+5', 'abc']) {
      expect(parseSignedEuroInput(text)).toBeNull()
    }
  })
})

describe('formatMonth', () => {
  it('shortStyle_isTheShortMonthName', () => {
    expect(formatMonth('2026-11')).toBe('nov')
    expect(formatMonth('2026-01')).toBe('jaan')
    expect(formatMonth('2026-10')).toBe('okt')
    expect(formatMonth('2026-12')).toBe('dets')
  })

  it('longStyle_hasMonthAndYear', () => {
    expect(formatMonth('2026-11', 'long')).toBe('november 2026')
  })
})

describe('plural', () => {
  it('oneIsSingular_otherCountsPlural', () => {
    expect(plural(1, 'liige', 'liiget')).toBe('1 liige')
    expect(plural(0, 'liige', 'liiget')).toBe('0 liiget')
    expect(plural(3, 'liige', 'liiget')).toBe('3 liiget')
  })
})
