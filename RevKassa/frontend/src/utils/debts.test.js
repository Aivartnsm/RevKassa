import { describe, expect, it } from 'vitest'
import { barMonthText, debtName, memberIdFromQuery, nothingOpenText, owedClass, owedText, unitText } from './debts'

// formatEuro puts a non-breaking space before €
const plain = text => text.replace(/\u00a0/g, ' ')

describe('owed', () => {
  it('debtIsRed_prepaidGreen_zeroNeutral', () => {
    expect(owedClass(1)).toEqual({ 'text-debt': true, 'text-prepaid': false })
    expect(owedClass(-1)).toEqual({ 'text-debt': false, 'text-prepaid': true })
    expect(owedClass(0)).toEqual({ 'text-debt': false, 'text-prepaid': false })
  })

  it('text_saysWhichWayWithoutASign', () => {
    expect(plain(owedText(3000))).toBe('Võlg 30,00 €')
    expect(plain(owedText(-1200))).toBe('Ettemaks 12,00 €')
    expect(plain(owedText(0))).toBe('Saldo 0,00 €')
  })

  it('nothingOpen_isWordedAsInTheSheet', () => {
    expect(plain(nothingOpenText(-1200))).toBe('Sellel liikmel võlgnevused puuduvad (ettemaks: 12,00 €).')
    expect(plain(nothingOpenText(0))).toBe('Sellel liikmel võlgnevused puuduvad (saldo: 0,00 €).')
  })
})

describe('member', () => {
  it('barMonth_isMonthThenYear', () => {
    expect(barMonthText('2026-12')).toBe('Baar 12-2026')
  })

  it('convent_onlyInTheActiveUnit', () => {
    expect(unitText({ mainUnit: 'ACTIVE', conventCityName: 'Tartu' })).toBe('Tegevkonvent · Tartu')
    expect(unitText({ mainUnit: 'ACTIVE', conventCityName: null })).toBe('Tegevkonvent')
    expect(unitText({ mainUnit: 'ALUMNI', conventCityName: 'Tartu' })).toBe('Vilistlaskogu')
    expect(unitText({ mainUnit: null, conventCityName: 'Tartu' })).toBe('')
  })

  it('name_isTheRegistersWhenThereIsOne', () => {
    expect(debtName({ registerName: 'Kask, Kaspar', memberName: 'Kaspar' })).toBe('Kask, Kaspar')
    expect(debtName({ registerName: null, memberName: 'Kaspar' })).toBe('Kaspar')
  })

  it.each([['3', 3], [undefined, null], ['', null], ['abc', null], ['-1', null], [['3', '4'], null]])('idFromQuery_%s', (value, id) => {
    expect(memberIdFromQuery(value)).toBe(id)
  })
})
