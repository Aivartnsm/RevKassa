import { describe, expect, it } from 'vitest'
import {
  balanceRows, barPasteText, barRows, canTake, countsOfRows, finishedMonths, keepChosen, monthRows, pasteText, rowCells, rowKey, rowPlace, summaryText, takeOverRequest
} from './sheetCheck'

// formatEuro puts a non-breaking space before €
const plain = text => text.replace(/\u00a0/g, ' ')
const values = changes => ({ name: 'Kask, Anu', amountCents: 1500, description: 'Reis', date: '2026-12-01', source: null, transactionType: null, note: null, ...changes })

const ADDED = { kind: 'CLAIM', row: 9, id: null, version: null, memberKnown: true, cityId: 1, sheet: values(), app: null }
const UNKNOWN = { ...ADDED, row: 10, memberKnown: false }
const CHANGED = { kind: 'RECEIPT', row: 5, id: 31, version: 2, memberKnown: true, cityId: 1, sheet: values({ amountCents: 2100 }), app: values({ name: null, amountCents: 2000, source: 'Swed Tartu', description: 'REIS' }) }
const DELETED = { kind: 'CLAIM', row: null, id: 31, version: 0, memberKnown: true, cityId: 2, sheet: null, app: values() }
const CHECK = { fileHash: 'abc', onlyInSheet: [ADDED, UNKNOWN], changed: [CHANGED], onlyInApp: [DELETED] }

describe('choosing', () => {
  it('request_hasTheChosenRows_andTheCityOnlyForANewOne', () => {
    const keys = [ADDED, CHANGED, DELETED].map(rowKey)

    expect(takeOverRequest(CHECK, keys, { [rowKey(ADDED)]: 2, [rowKey(CHANGED)]: 2 })).toEqual({
      fileHash: 'abc',
      rows: [
        { kind: 'CLAIM', row: 9, id: null, version: null, cityId: 2 },
        { kind: 'RECEIPT', row: 5, id: 31, version: 2, cityId: null },
        { kind: 'CLAIM', row: null, id: 31, version: 0, cityId: null }
      ]
    })
    expect(takeOverRequest(CHECK, [], {}).rows).toEqual([])
  })

  it('unknownMember_cannotBeTaken_butCanBeDeleted', () => {
    expect([ADDED, UNKNOWN, CHANGED, { ...DELETED, memberKnown: false }].map(canTake)).toEqual([true, false, true, true])
  })

  it('comparedAgain_keepsOnlyWhatIsAsItWas', () => {
    const again = { ...CHECK, changed: [{ ...CHANGED, version: 3 }] }

    expect(keepChosen([ADDED, CHANGED, DELETED].map(rowKey), again)).toEqual([rowKey(ADDED), rowKey(DELETED)])
  })

  it('counts_leaveOutWhatThereIsNone', () => {
    expect(countsOfRows([ADDED, CHANGED, DELETED, DELETED], ['lisada', 'muuta', 'kustutada'])).toBe('lisada 1, muuta 1, kustutada 2')
    expect(countsOfRows([DELETED], ['lisada', 'muuta', 'kustutada'])).toBe('kustutada 1')
  })
})

describe('rows', () => {
  it('changedRow_showsTheOldValueOnlyWhereItChanges', () => {
    const cells = rowCells(CHANGED)

    expect(cells.name).toEqual({ text: 'Kask, Anu', old: 'Maksja teadmata' })
    expect([cells.amount.text, cells.amount.old].map(plain)).toEqual(['21,00 €', '20,00 €'])
    expect(cells.description.old).toBeNull()
    // The sheet's empty cell leaves the app's source
    expect(cells.source).toEqual({ text: 'Swed Tartu', old: null })
  })

  it('rowOfOneSide_hasNoOldValues', () => {
    expect(Object.values(rowCells(ADDED)).every(cell => cell.old === null)).toBe(true)
    expect(rowCells(DELETED).date).toEqual({ text: '01.12.2026', old: null })
    expect([rowPlace(ADDED), rowPlace(DELETED)]).toEqual(['Nõue · tabelis rida 9', 'Nõue'])
  })
})

describe('pasting', () => {
  it('row_goesIntoTheSheetsColumns', () => {
    expect(pasteText([DELETED, { ...DELETED, app: values({ name: null, source: 'Sularaha', transactionType: 'MK', note: 'Vaata\tüle\nhiljem' }) }]))
      .toBe('Kask, Anu\t15,00\tReis\t01.12.2026\t\t\t\n\t15,00\tReis\t01.12.2026\tSularaha\tMK\tVaata üle hiljem')
  })

  it('textLikeAFormula_staysText', () => {
    expect(pasteText([{ app: values({ description: '=1+1', note: '"tsitaat' }) }])).toBe('Kask, Anu\t15,00\t\'=1+1\t01.12.2026\t\t\t\'"tsitaat')
  })

  it('bar_isAClaimOnTheLastDay_withoutThoseNotInTheRegister', () => {
    expect(barPasteText([{ registerName: 'Kask, Anu', month: '2028-02', amountCents: 450 }, { registerName: null, month: '2028-02', amountCents: 100 }]))
      .toBe('Kask, Anu\t4,50\tBaar 02-2028\t29.02.2028')
  })

  it('months_areTheFinishedOnes_inClubTime', () => {
    expect(finishedMonths(new Date('2026-12-31T22:30:00Z')).slice(0, 2)).toEqual(['2026-12', '2026-11'])
    expect(finishedMonths(new Date('2026-12-31T21:30:00Z'))).toHaveLength(12)
    expect(finishedMonths(new Date('2026-12-31T21:30:00Z'))[0]).toBe('2026-11')
  })
})

describe('sums', () => {
  it('balances_sayDebtOrPrepayment', () => {
    const [known, unknown] = balanceRows([{ memberId: 7, name: 'Kask, Anu', sheetCents: 3500, appCents: -1000 }, { memberId: null, name: 'Uus, Liige', sheetCents: 500, appCents: 0 }])

    expect([known.sheet, known.app].map(plain)).toEqual(['võlg 35,00 €', 'ettemaks 10,00 €'])
    expect(unknown.place).toMatch(/^pole rakenduses · /)
  })

  it('month_showsOnlyWhatDiffers', () => {
    const rows = monthRows([{ month: '2026-12', sheetSettledCents: 100, appSettledCents: 100, sheetSettledCount: 1, appSettledCount: 2, sheetReceivedCents: 0, appReceivedCents: 300 }])

    expect(rows.map(row => [row.label, row.place, plain(row.sheet), plain(row.app)])).toEqual([
      ['Tasutud nõuete arv', 'detsember 2026', '1', '2'], ['Laekumised', 'detsember 2026', '0,00 €', '3,00 €']
    ])
  })

  it('bar_namesTheSheetsClaim', () => {
    expect(barRows([{ name: 'Kask, Anu', month: '2026-12', sheetCents: 600, appCents: 500 }])[0].place).toBe('Baar 12-2026')
  })
})

it('summary_listsWhatDiffers', () => {
  const none = { onlyInSheetCount: 0, onlyInAppCount: 0, changedCount: 0, orderCount: 0, balanceCount: 0, monthCount: 0, barCount: 0 }

  expect(summaryText(none)).toBe('kõik klapib')
  expect(summaryText({ ...none, onlyInSheetCount: 2, changedCount: 1, orderCount: 1, monthCount: 3 }))
    .toBe('2 ainult tabelis, 1 muudetud, 1 liige teises järjekorras, 3 kuud')
})
