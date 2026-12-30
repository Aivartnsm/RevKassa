import { describe, expect, it } from 'vitest'
import { findTreasurerProblem, formerLabel, searchMembers, treasurerFacts, treasurerFormFor, treasurerRequest } from './memberTreasurer'

const SAVED = {
  registerName: 'Kuusk, Karl', mainUnit: 'ALUMNI', conventCityId: 1, residenceCityId: 2, resigned: true, resignedOn: '2025-03-01',
  deceased: false, duesExemptUntil: '2026-12-31', repartExemptUntil: '9999-12-31', agreement: 'osade kaupa', comment: 'helista', disciplined: true
}

describe('treasurerFormFor and treasurerRequest', () => {
  it('savedData_comesBackUnchanged', () => {
    expect(treasurerRequest(treasurerFormFor(SAVED))).toEqual(SAVED)
  })

  it('newMember_hasNothingSet', () => {
    expect(treasurerRequest(treasurerFormFor(null))).toEqual({
      registerName: null, mainUnit: null, conventCityId: null, residenceCityId: null, resigned: false, resignedOn: null,
      deceased: false, duesExemptUntil: null, repartExemptUntil: null, agreement: null, comment: null, disciplined: false
    })
  })

  it('exemptions_areReadAsKindAndDate', () => {
    const form = treasurerFormFor(SAVED)
    expect([form.duesExemption, form.duesExemptUntil]).toEqual(['UNTIL', '2026-12-31'])
    expect([form.repartExemption, form.repartExemptUntil]).toEqual(['NO_END', ''])
  })

  it('exemptionTakenAway_dropsTheDate', () => {
    expect(treasurerRequest({ ...treasurerFormFor(SAVED), duesExemption: 'NONE' }).duesExemptUntil).toBeNull()
  })

  it('notResignedAnyMore_dropsTheDate', () => {
    expect(treasurerRequest({ ...treasurerFormFor(SAVED), resigned: false }).resignedOn).toBeNull()
  })

  it('resignedWithoutADate_isAllowed', () => {
    const form = { ...treasurerFormFor(SAVED), resignedOn: '' }
    expect(findTreasurerProblem(form)).toBeNull()
    expect(treasurerRequest(form)).toMatchObject({ resigned: true, resignedOn: null })
  })
})

describe('findTreasurerProblem', () => {
  it('exemptionUntilWithoutADate_isAMistake', () => {
    expect(findTreasurerProblem({ ...treasurerFormFor(null), duesExemption: 'UNTIL' }).field).toBe('duesExemptUntil')
    expect(findTreasurerProblem({ ...treasurerFormFor(null), repartExemption: 'UNTIL' }).field).toBe('repartExemptUntil')
  })

  it('yearTypedShort_isAMistake', () => {
    expect(findTreasurerProblem({ ...treasurerFormFor(null), resigned: true, resignedOn: '0026-01-01' }).field).toBe('resignedOn')
  })
})

describe('treasurerFacts', () => {
  it('showsOnlyWhatIsSet', () => {
    expect(treasurerFacts({ registerName: 'Kuusk, Karl', resigned: true, duesExemptUntil: '9999-12-31' })).toEqual([
      { label: 'Nimi registris', text: 'Kuusk, Karl' },
      { label: 'Välja arvatud', text: 'kuupäev teadmata' },
      { label: 'Liikmemaksu vabastus', text: 'tähtajatu' }
    ])
    expect(treasurerFacts(null)).toEqual([])
  })
})

describe('members list', () => {
  const karl = { displayName: 'Karl', treasurer: { registerName: 'Kuusk, Karl' } }
  const mari = { displayName: 'Mari Õun', treasurer: null }

  it('search_looksAtBothNames', () => {
    expect(searchMembers([karl, mari], ' kuusk ')).toEqual([karl])
    expect(searchMembers([karl, mari], 'õun')).toEqual([mari])
    expect(searchMembers([karl, mari], '')).toEqual([karl, mari])
  })

  it('formerLabel_deceasedBeforeResigned', () => {
    expect(formerLabel({ treasurer: { resigned: true, deceased: true } })).toBe('Surnud')
    expect(formerLabel({ treasurer: { resigned: true } })).toBe('Välja arvatud')
    expect(formerLabel(mari)).toBe('')
  })
})
