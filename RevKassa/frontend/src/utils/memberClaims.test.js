import { describe, expect, it } from 'vitest'
import { openRows } from '@/utils/memberClaims'
import { formatEuro } from '@/utils/format'

const TODAY = '2027-01-01'
const claim = { claimId: 1, description: 'Liikmemaks', dueDate: '2027-01-01', amountCents: 1500, remainingCents: 1500 }

function city(fields) {
  return { claims: [], barMonths: [], creditCents: 0, ...fields }
}

describe('openRows', () => {
  it('lists claims with due dates and then the bar by month', () => {
    const rows = openRows(city({ claims: [claim], barMonths: [{ month: '2026-12', amountCents: 400, remainingCents: 400 }] }), TODAY)
    expect(rows).toEqual([
      { key: 'claim-1', title: 'Liikmemaks', meta: 'Tähtaeg 01.01.2027', amountCents: 1500, isLate: false },
      { key: 'bar-2026-12', title: 'Baar · detsember 2026', meta: 'Ostud baarist', amountCents: 400, isLate: false }
    ])
  })

  it('marks a claim late from the day after its due date', () => {
    const [row] = openRows(city({ claims: [{ ...claim, dueDate: '2026-12-31' }] }), TODAY)
    expect(row.isLate).toBe(true)
    expect(row.meta).toBe('Tähtaeg 31.12.2026 · üle tähtaja')
  })

  it('shows the whole amount of a partly paid row', () => {
    const rows = openRows(city({ claims: [{ ...claim, remainingCents: 500 }], barMonths: [{ month: '2026-12', amountCents: 400, remainingCents: 100 }] }), TODAY)
    expect(rows[0]).toMatchObject({ amountCents: 500, meta: 'Tähtaeg 01.01.2027 · osaliselt tasutud, kokku ' + formatEuro(1500) })
    expect(rows[1].meta).toBe('Ostud baarist · osaliselt tasutud, kokku ' + formatEuro(400))
  })

  it('adds up to the debt when a claim is negative', () => {
    const rows = openRows(city({ claims: [claim], creditCents: 300 }), TODAY)
    expect(rows[1]).toMatchObject({ title: 'Miinusega nõuded', amountCents: -300 })
    expect(rows.reduce((sum, row) => sum + row.amountCents, 0)).toBe(1200)
  })

  it('is empty when nothing is owed', () => {
    expect(openRows(city({}), TODAY)).toEqual([])
  })
})
