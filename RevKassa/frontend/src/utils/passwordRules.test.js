import { describe, expect, it } from 'vitest'
import { checkPasswordRules, isPasswordValid } from './passwordRules'

function brokenRules(password) {
  return checkPasswordRules(password).filter(rule => !rule.isMet).map(rule => rule.id)
}

describe('isPasswordValid', () => {
  it('goodPassword_isValid', () => {
    expect(isPasswordValid('Kevad-Tuleb-2027')).toBe(true)
  })

  it('backendBootstrapExample_isValid', () => {
    expect(isPasswordValid('Bootstrap-Pass-91x')).toBe(true)
  })

  it('emptyPassword_isNotValid', () => {
    expect(isPasswordValid('')).toBe(false)
  })
})

describe('checkPasswordRules', () => {
  it('nineCharacters_breaksMinLength', () => {
    expect(brokenRules('Kevad-Tu9')).toEqual(['minLength'])
  })

  it('tenCharacters_isLongEnough', () => {
    expect(brokenRules('Kevad-Tu9x')).toEqual([])
  })

  it('accentedLetters_countAsOneCharacterEach', () => {
    expect(brokenRules('Õõõ').includes('minLength')).toBe(true)
    expect(brokenRules('Jää-Öö-Ülo').includes('minLength')).toBe(false)
  })

  it('over72Bytes_breaksMaxBytes', () => {
    expect(brokenRules('Ä' + 'õ-'.repeat(36))).toContain('maxBytes')
  })

  it('missingUppercaseLowercaseAndSpecial_areReported', () => {
    expect(brokenRules('kevadtulebx')).toEqual(['uppercase', 'special'])
    expect(brokenRules('KEVADTULEB-X')).toEqual(['lowercase'])
  })

  it('spaceIsNotASpecialCharacter', () => {
    expect(brokenRules('Kevad Tuleb x')).toContain('special')
  })

  it('sameCharacterThreeTimes_ignoringCase_isBroken', () => {
    expect(brokenRules('ParoOol-Kevad')).toContain('noRepeat')
    expect(brokenRules('Paroo-l-Kevad')).not.toContain('noRepeat')
  })

  it('threeLettersOrDigitsInSequence_upOrDown_isBroken', () => {
    expect(brokenRules('Kevad-aBc-Tuli')).toContain('noSequence')
    expect(brokenRules('Kevad-321-Tuli')).toContain('noSequence')
    expect(brokenRules('Kevad-ab-12-Tuli')).not.toContain('noSequence')
  })

  it('sequenceAcrossLetterAndDigit_doesNotCount', () => {
    expect(brokenRules('Kevad-9:;-Tuli')).not.toContain('noSequence')
  })

  it('maxBytesRule_isHiddenWhenMet', () => {
    const rule = checkPasswordRules('Kevad-Tuleb-2027').find(r => r.id === 'maxBytes')
    expect(rule.hiddenWhenMet).toBe(true)
  })
})
