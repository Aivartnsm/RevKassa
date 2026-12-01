import { describe, expect, it } from 'vitest'
import { actionLabel, actorLabel, categoryLabel, loginMethodLabel } from './auditLog'

describe('auditLog', () => {
  it('shows actions and categories in Estonian, unknown ones as their code', () => {
    expect(actionLabel('PRODUCT_UPDATED')).toBe('Muutis toodet')
    expect(actionLabel('SOMETHING_NEW')).toBe('SOMETHING_NEW')
    expect(categoryLabel('CASH')).toBe('Kassa')
  })

  it('names the actor, the system or an unknown person', () => {
    expect(actorLabel({ actorName: 'Liis Lepp', action: 'LOGIN' })).toBe('Liis Lepp')
    expect(actorLabel({ actorName: null, action: 'MEMBERSHIP_CHARGED' })).toBe('Süsteem')
    expect(actorLabel({ actorName: null, action: 'LOGIN_FAILED' })).toBe('Tundmatu')
  })

  it('shows how the actor was logged in', () => {
    expect(loginMethodLabel('PIN')).toBe('PIN')
    expect(loginMethodLabel('PASSWORD')).toBe('parool')
    expect(loginMethodLabel(null)).toBe('')
  })
})
