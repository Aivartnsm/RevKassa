import { describe, expect, it } from 'vitest'
import { invalidFields, isListChanged, isSameRepart, repartFromForm, rowsFromPreview, toClaimRows, withCompanion, withMember } from './repart'

const REPART = { amountCents: 1001, description: 'Kommers', date: '2027-01-01' }
const PREVIEW = {
  rows: [
    { memberId: 7, memberName: 'Anu', registerName: 'Kask, Anu', levelName: 'ksv!', active: true, sharePercent: 100, amountCents: 1001, description: 'Kommers' },
    { memberId: 8, memberName: 'Mati Lepp', registerName: null, levelName: 'lihtl!', active: false, sharePercent: 50, amountCents: 501, description: 'Kommers' },
    { memberId: 9, memberName: 'Uku', registerName: 'Mänd, Uku', levelName: 'ksv!', active: true, sharePercent: 0, amountCents: 0, description: 'Kommers (30 klubi)' }
  ]
}

describe('list', () => {
  it('preview_saysWhyTheShareIsSmaller', () => {
    const rows = rowsFromPreview(PREVIEW)

    expect(rows.map(row => [row.name, row.meta, row.amount])).toEqual([
      ['Kask, Anu', 'ksv!', '10,01'], ['Mati Lepp', 'lihtl! · pool summast · konto suletud', '5,01'], ['Mänd, Uku', 'ksv! · 30-klubi', '0,00']
    ])
    expect(isListChanged(rows, PREVIEW)).toBe(false)
  })

  it('companion_comesAfterTheMember_withAWholeShare', () => {
    const once = withCompanion(rowsFromPreview(PREVIEW), '8', REPART)
    const twice = withCompanion(once, '8', REPART)

    expect(toClaimRows(once)[2]).toEqual({ memberId: 8, amountCents: 1001, description: 'Kommers (+kaaslane)' })
    expect(new Set(twice.map(row => row.key)).size).toBe(5)
    expect(isListChanged(once, PREVIEW)).toBe(true)
  })

  it('addedMember_isLast_andKeysStayDifferentAfterARemoval', () => {
    const member = { memberId: 12, displayName: 'Kai Saar', levelName: 'vil!' }
    const added = withMember(withMember(rowsFromPreview(PREVIEW), member, REPART), member, REPART).filter(row => row.key !== '+1')

    expect(added.at(-1)).toMatchObject({ memberId: 12, name: 'Kai Saar', amount: '10,01', description: 'Kommers' })
    expect(withMember(added, member, REPART).at(-1).key).toBe('+3')
  })

  it('wrongFields_areNamed', () => {
    const [row] = rowsFromPreview(PREVIEW)

    expect(invalidFields(row)).toEqual([])
    expect(invalidFields({ ...row, amount: '0' })).toEqual([])
    expect(invalidFields({ ...row, amount: '-5', description: ' ' })).toEqual(['amount', 'description'])
    expect(invalidFields({ ...row, amount: '100000,01' })).toEqual(['amount'])
  })
})

describe('form', () => {
  it('repart_needsAnAmountATextAndADate', () => {
    const form = { amount: '10,01', description: ' Kommers ', date: '2027-01-01' }

    expect(repartFromForm(form)).toEqual(REPART)
    for (const wrong of [{ amount: '0' }, { amount: 'kümme' }, { amount: '100000,01' }, { description: ' ' }, { date: '' }]) {
      expect(repartFromForm({ ...form, ...wrong })).toBeNull()
    }
  })

  it('sameRepart_comparesAllThree', () => {
    expect(isSameRepart(REPART, { ...REPART })).toBe(true)
    expect(isSameRepart(REPART, { ...REPART, date: '2027-01-02' })).toBe(false)
    expect(isSameRepart(null, null)).toBe(false)
  })
})
