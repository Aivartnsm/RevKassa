import { describe, expect, it } from 'vitest'
import { memberErrorFor, purchaseLinesText, toMemberUpdateRequest } from './members'

describe('toMemberUpdateRequest', () => {
  const loaded = {
    memberId: 2, displayName: 'Kaspar Kask', email: 'kaspar@example.org', role: 'MEMBER', active: true, feeExempt: false,
    levelId: 1, levelName: 'Täisliige', balanceCents: -3240, passwordSet: true, createdAt: 'x', version: 3
  }

  it('keepsEditableFieldsAndVersionOnly', () => {
    expect(toMemberUpdateRequest(loaded)).toEqual({
      displayName: 'Kaspar Kask', email: 'kaspar@example.org', role: 'MEMBER', active: true, feeExempt: false, levelId: 1, version: 3
    })
  })

  it('changesOverrideFields', () => {
    expect(toMemberUpdateRequest(loaded, { feeExempt: true }).feeExempt).toBe(true)
  })
})

describe('memberErrorFor', () => {
  const apiError = (status, data) => ({ response: { status, data } })

  it('conflict_isMarked', () => {
    expect(memberErrorFor(apiError(409, { errorCode: 105 })).isConflict).toBe(true)
  })

  it('emailTaken_pointsToTheEmailField', () => {
    expect(memberErrorFor(apiError(403, { errorCode: 133 }))).toEqual({ isConflict: false, field: 'email', message: 'See e-post on juba teisel liikmel.' })
  })

  it('lastAdmin_hasItsOwnMessage', () => {
    expect(memberErrorFor(apiError(403, { errorCode: 134 })).message).toBe('Vähemalt üks aktiivne admin peab jääma.')
  })

  it('badEmailFromServer_pointsToTheEmailField', () => {
    expect(memberErrorFor(apiError(400, { errorCode: 103, fieldErrors: { email: 'must be a well-formed email address' } })).field).toBe('email')
  })

  it('networkError_isAConnectionMessage', () => {
    expect(memberErrorFor(new Error('Network Error')).message).toMatch(/^Serveriga ei saanud ühendust/)
  })
})

describe('purchaseLinesText', () => {
  it('quantityTimesName_commaSeparated', () => {
    expect(purchaseLinesText([{ quantity: 2, name: 'Saku Originaal' }, { quantity: 1, name: 'Õllenaut IPA' }]))
      .toBe('2 × Saku Originaal, 1 × Õllenaut IPA')
  })
})
