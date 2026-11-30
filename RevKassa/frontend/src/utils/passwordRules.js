// The same rules as the backend (infrastructure/validation/PasswordRules.java), checked while typing. The server
// checks again: this list only helps the member to pick a password it will accept.
export const MIN_LENGTH = 10
export const MAX_BYTES = 72
const MAX_IN_A_ROW = 2

const UPPERCASE = /\p{Lu}/u
const LOWERCASE = /\p{Ll}/u
const LETTER = /\p{L}/u
const DIGIT = /\p{Nd}/u
const WHITESPACE = /\s/u

// hiddenWhenMet: shown only when broken, so the list stays short
export const PASSWORD_RULES = [
  { id: 'minLength', label: 'Vähemalt ' + MIN_LENGTH + ' märki', isMet: password => characters(password).length >= MIN_LENGTH },
  {
    id: 'maxBytes',
    label: 'Liiga pikk: kuni ' + MAX_BYTES + ' baiti (täpitähed ja erimärgid võtavad rohkem)',
    isMet: password => new TextEncoder().encode(password).length <= MAX_BYTES,
    hiddenWhenMet: true
  },
  { id: 'uppercase', label: 'Suurtäht', isMet: password => UPPERCASE.test(password) },
  { id: 'lowercase', label: 'Väiketäht', isMet: password => LOWERCASE.test(password) },
  { id: 'special', label: 'Erimärk (nt ! ? - _ # .)', isMet: password => characters(password).some(isSpecial) },
  { id: 'noRepeat', label: 'Sama märk mitte kolm korda järjest (aaa)', isMet: password => !hasRepeatedCharacter(password) },
  { id: 'noSequence', label: 'Mitte kolm järjestikust tähte või numbrit (abc, 123, cba)', isMet: password => !hasSequence(password) }
]

// [{ id, label, isMet, hiddenWhenMet }] for showing the list
export function checkPasswordRules(password) {
  return PASSWORD_RULES.map(rule => ({
    id: rule.id,
    label: rule.label,
    isMet: rule.isMet(password),
    hiddenWhenMet: rule.hiddenWhenMet === true
  }))
}

export function isPasswordValid(password) {
  return PASSWORD_RULES.every(rule => rule.isMet(password))
}

// Code points, not UTF-16 units, as Java's codePoints()
function characters(password) {
  return Array.from(password)
}

function isSpecial(character) {
  return !LETTER.test(character) && !DIGIT.test(character) && !WHITESPACE.test(character)
}

// Upper and lower case count as the same character for the last two rules
function normalized(password) {
  return characters(password).map(character => character.toLowerCase())
}

function hasRepeatedCharacter(password) {
  const chars = normalized(password)
  for (let i = MAX_IN_A_ROW; i < chars.length; i++) {
    if (chars[i] === chars[i - 1] && chars[i - 1] === chars[i - 2]) {
      return true
    }
  }
  return false
}

// Up ("abc", "123") or down ("cba", "321"); only within letters or within digits, so "9:;" does not count
function hasSequence(password) {
  const codes = normalized(password).map(character => character.codePointAt(0))
  const chars = normalized(password)
  for (let i = MAX_IN_A_ROW; i < codes.length; i++) {
    const step = codes[i - 1] - codes[i - 2]
    const sameKind = isSameKind(chars[i - 2], chars[i - 1]) && isSameKind(chars[i - 1], chars[i])
    if (sameKind && Math.abs(step) === 1 && codes[i] - codes[i - 1] === step) {
      return true
    }
  }
  return false
}

function isSameKind(first, second) {
  return (LETTER.test(first) && LETTER.test(second)) || (DIGIT.test(first) && DIGIT.test(second))
}
