import { describe, expect, it } from 'vitest'
import {
  cityReasonText, countsText, differenceLabel, differencePlace, duplicatesOnFoundAccounts, duplicateText, filterMembers, holdsRegisterName, importRequest,
  keepChoices, MEMBER_VIEWS, memberMeta, problemGroups, usedAccountIds, withChoice
} from './sheetImport'

// formatEuro puts a non-breaking space before €
const plain = text => text.replace(/\u00a0/g, ' ')

const ANU = { registerName: 'Kask, Anu', inRegister: true, memberId: 7, cityId: 1, cityReason: 'CONVENT', levelName: 'ksv!', claimCount: 3, receiptCount: 1 }
const UKU = { registerName: 'Mänd, Uku', inRegister: true, memberId: null, cityId: 2, cityReason: 'RESIDENCE', levelName: 'vil!', resigned: true, claimCount: 1, receiptCount: 0 }
const KES = { registerName: 'Isik, Kes', inRegister: false, memberId: null, cityId: 1, cityReason: 'DEFAULT', levelName: 'reb!', claimCount: 1, receiptCount: 0 }
const MEMBERS = [ANU, UKU, KES]

describe('choices', () => {
  it('cityAlone_keepsTheAccountThePreviewFound', () => {
    const choices = withChoice({}, ANU, 'cityId', 2)

    expect(importRequest({ fileHash: 'abc', members: MEMBERS }, choices)).toEqual({
      fileHash: 'abc', members: [{ registerName: 'Kask, Anu', cityId: 2, memberId: 7 }]
    })
  })

  it('newMemberInsteadOfAnAccount_isSentAsNull', () => {
    const choices = withChoice({}, ANU, 'memberId', null)

    expect(importRequest({ fileHash: 'abc', members: MEMBERS }, choices).members).toEqual([{ registerName: 'Kask, Anu', cityId: 1, memberId: null }])
    expect(usedAccountIds(MEMBERS, choices)).toEqual([])
  })

  it('backToThePreviewsValue_isNoChange', () => {
    const both = withChoice(withChoice({}, ANU, 'cityId', 2), ANU, 'memberId', 9)

    expect(withChoice(both, ANU, 'cityId', 1)).toEqual({ 'Kask, Anu': { memberId: 9 } })
    expect(withChoice(withChoice(both, ANU, 'cityId', 1), ANU, 'memberId', 7)).toEqual({})
    expect(usedAccountIds(MEMBERS, both)).toEqual([9])
  })

  it('nothingChanged_sendsNobody', () => {
    expect(importRequest({ fileHash: 'abc', members: MEMBERS }, {}).members).toEqual([])
  })

  it('correctedFile_keepsOnlyWhatIsStillAChange', () => {
    const choices = { 'Kask, Anu': { cityId: 2 }, 'Mänd, Uku': { cityId: 1, memberId: 5 }, 'Läinud, Liige': { cityId: 2 } }

    expect(keepChoices(choices, [{ ...ANU, cityId: 2 }, UKU])).toEqual({ 'Mänd, Uku': { cityId: 1, memberId: 5 } })
  })
})

describe('people', () => {
  it('views_goByThePreviewsGuess', () => {
    const choices = withChoice({}, UKU, 'cityId', 1)
    const namesIn = view => filterMembers(MEMBERS, view, '', choices).map(member => member.registerName)

    expect(MEMBER_VIEWS.map(view => namesIn(view.value))).toEqual([
      ['Kask, Anu', 'Mänd, Uku', 'Isik, Kes'], ['Mänd, Uku', 'Isik, Kes'], ['Kask, Anu'], ['Isik, Kes'], ['Mänd, Uku']
    ])
    expect(filterMembers(MEMBERS, 'ALL', ' MÄND', {})).toEqual([UKU])
  })

  it('cityReason_isTheAdminsAfterAChange', () => {
    expect(cityReasonText(UKU, {})).toBe('oletus: elukoha järgi')
    expect(cityReasonText(UKU, withChoice({}, UKU, 'cityId', 1))).toBe('sinu valik')
  })

  it('meta_tellsWhatIsSpecial', () => {
    expect(memberMeta(ANU)).toBe('ksv! · 3 nõuet, 1 laekumine')
    expect(memberMeta(UKU)).toBe('vil! · välja arvatud · 1 nõue, 0 laekumist')
    expect(memberMeta(KES)).toBe('reb! · pole registris · 1 nõue, 0 laekumist')
  })

  it('registerName_isComparedAsTheServerDoes', () => {
    expect(holdsRegisterName({ treasurer: { registerName: 'KASK, Anu ' } }, 'Kask, Anu')).toBe(true)
    expect(holdsRegisterName({ treasurer: { registerName: null } }, 'Kask, Anu')).toBe(false)
    expect(holdsRegisterName(undefined, 'Kask, Anu')).toBe(false)
  })
})

describe('texts', () => {
  it('problems_areGrouped_blockingFirst', () => {
    const groups = problemGroups([
      { kind: 'EMAIL_MISSING', blocking: false, page: 'Andmed', row: 3, registerName: 'Mänd, Uku' },
      { kind: 'NOT_IN_REGISTER', blocking: false, page: null, row: null, registerName: 'Isik, Kes' },
      { kind: 'NAME_REPEATED', blocking: true, page: 'Andmed', row: 5, registerName: 'Saar, Kai' },
      { kind: 'EMAIL_MISSING', blocking: false, page: 'Andmed', row: 4, registerName: 'Lepp, Mati' }
    ])

    expect(groups.map(group => [group.kind, group.blocking, group.places])).toEqual([
      ['NAME_REPEATED', true, ['Saar, Kai · Andmed, rida 5']],
      ['NOT_IN_REGISTER', false, ['Isik, Kes']],
      ['EMAIL_MISSING', false, ['Mänd, Uku · Andmed, rida 3', 'Lepp, Mati · Andmed, rida 4']]
    ])
  })

  it('difference_tellsThePageOfTheRow', () => {
    const claim = { kind: 'CLAIM_REMAINING', row: 4, registerName: 'Kask, Anu', label: 'Kommers' }

    expect(differenceLabel(claim)).toBe('Nõude jääk')
    expect(differencePlace(claim)).toBe('Kask, Anu · Kommers · Nõuded, rida 4')
    expect(differencePlace({ kind: 'RECEIPT_STATUS', row: 5, registerName: null, label: null })).toBe('Laekumised, rida 5')
    expect(differencePlace({ kind: 'RECENT_MONTH', row: null, registerName: null, label: '2026-09' })).toBe('2026-09')
  })

  it('duplicate_saysWhatItIs', () => {
    const row = { row: 2, registerName: 'Kask, Anu', amountCents: 1500, date: '2026-09-01' }

    expect(plain(duplicateText({ ...row, claimId: 3, receiptId: null, description: 'Liikmemaks' })))
      .toBe('Kask, Anu · nõue 15,00 € 01.09.2026 (Liikmemaks) · tabelis rida 2')
    expect(plain(duplicateText({ ...row, claimId: null, receiptId: 4, description: null }))).toBe('Kask, Anu · laekumine 15,00 € 01.09.2026 · tabelis rida 2')
  })

  // The row may have the name in other letters than the register
  it('duplicates_ofAPersonMovedToAnotherAccount_areLeftOut', () => {
    const preview = { members: MEMBERS, duplicates: [{ registerName: 'KASK, Anu', claimId: 3 }, { registerName: 'Mänd, Uku', claimId: 4 }] }

    expect(duplicatesOnFoundAccounts(preview, withChoice({}, ANU, 'cityId', 2))).toHaveLength(2)
    expect(duplicatesOnFoundAccounts(preview, withChoice({}, ANU, 'memberId', null))).toEqual([{ registerName: 'Mänd, Uku', claimId: 4 }])
  })

  it('counts_areInWords', () => {
    expect(countsText(1, 2, 1)).toBe('1 liige, 2 nõuet ja 1 laekumine')
  })
})
