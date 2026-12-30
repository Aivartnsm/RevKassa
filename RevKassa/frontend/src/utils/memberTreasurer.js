import { formatDate } from '@/utils/format'

// The server's date for an exemption without an end
export const NO_END = '9999-12-31'

export const EXEMPTION_OPTIONS = [
  { value: 'NONE', label: 'Pole' },
  { value: 'UNTIL', label: 'Kuni kuupäevani' },
  { value: 'NO_END', label: 'Tähtajatu' }
]

export const MAIN_UNIT_LABELS = { ACTIVE: 'Tegevkonvent', ALUMNI: 'Vilistlaskogu' }

const FIRST_DATE = '1900-01-01'
const LAST_DATE = '2100-12-31'

// The treasurer's part of the member form; null = a new member
export function treasurerFormFor(treasurer) {
  const data = treasurer || {}
  return {
    registerName: data.registerName || '',
    mainUnit: data.mainUnit || null,
    conventCityId: data.conventCityId || null,
    residenceCityId: data.residenceCityId || null,
    resigned: Boolean(data.resigned),
    resignedOn: data.resignedOn || '',
    deceased: Boolean(data.deceased),
    disciplined: Boolean(data.disciplined),
    duesExemption: exemptionKind(data.duesExemptUntil),
    duesExemptUntil: exemptionDate(data.duesExemptUntil),
    repartExemption: exemptionKind(data.repartExemptUntil),
    repartExemptUntil: exemptionDate(data.repartExemptUntil),
    agreement: data.agreement || '',
    comment: data.comment || ''
  }
}

// All of it: the server empties what is left out
export function treasurerRequest(form) {
  return {
    registerName: form.registerName.trim() || null,
    mainUnit: form.mainUnit,
    conventCityId: form.conventCityId,
    residenceCityId: form.residenceCityId,
    resigned: form.resigned,
    resignedOn: (form.resigned && form.resignedOn) || null,
    deceased: form.deceased,
    duesExemptUntil: exemptUntil(form.duesExemption, form.duesExemptUntil),
    repartExemptUntil: exemptUntil(form.repartExemption, form.repartExemptUntil),
    agreement: form.agreement.trim() || null,
    comment: form.comment.trim() || null,
    disciplined: form.disciplined
  }
}

// { field, message } of the first mistake, or null
export function findTreasurerProblem(form) {
  if (form.resigned && form.resignedOn && !isSensibleDate(form.resignedOn)) {
    return { field: 'resignedOn', message: 'Kontrolli väljaarvamise kuupäeva.' }
  }
  if (form.duesExemption === 'UNTIL' && !isSensibleDate(form.duesExemptUntil)) {
    return { field: 'duesExemptUntil', message: 'Vali liikmemaksu vabastuse viimane päev.' }
  }
  if (form.repartExemption === 'UNTIL' && !isSensibleDate(form.repartExemptUntil)) {
    return { field: 'repartExemptUntil', message: 'Vali reparti vabastuse viimane päev.' }
  }
  return null
}

// { label, text } rows for someone who may only look; empty fields are left out
export function treasurerFacts(treasurer) {
  if (!treasurer) {
    return []
  }
  return [
    { label: 'Nimi registris', text: treasurer.registerName },
    { label: 'Üksus', text: MAIN_UNIT_LABELS[treasurer.mainUnit] },
    { label: 'Konvent', text: treasurer.conventCityName },
    { label: 'Elukoht', text: treasurer.residenceCityName },
    { label: 'Välja arvatud', text: treasurer.resigned && (treasurer.resignedOn ? formatDate(treasurer.resignedOn) : 'kuupäev teadmata') },
    { label: 'Surnud', text: treasurer.deceased && 'jah' },
    { label: 'Juhtsitud', text: treasurer.disciplined && 'jah' },
    { label: 'Liikmemaksu vabastus', text: exemptionText(treasurer.duesExemptUntil) },
    { label: 'Reparti vabastus', text: exemptionText(treasurer.repartExemptUntil) },
    { label: 'Kokkulepe', text: treasurer.agreement },
    { label: 'Laekuri kommentaar', text: treasurer.comment }
  ].filter(fact => fact.text)
}

// "Surnud", "Välja arvatud" or '' for a present member
export function formerLabel(member) {
  const treasurer = member.treasurer || {}
  if (treasurer.deceased) {
    return 'Surnud'
  }
  return treasurer.resigned ? 'Välja arvatud' : ''
}

// By the shown name or the register name, case ignored
export function searchMembers(members, text) {
  const searched = text.trim().toLowerCase()
  return members.filter(member => [member.displayName, (member.treasurer || {}).registerName]
    .some(name => name && name.toLowerCase().includes(searched)))
}

function exemptionKind(until) {
  if (!until) {
    return 'NONE'
  }
  return until === NO_END ? 'NO_END' : 'UNTIL'
}

function exemptionDate(until) {
  return exemptionKind(until) === 'UNTIL' ? until : ''
}

function exemptUntil(kind, date) {
  if (kind === 'NO_END') {
    return NO_END
  }
  return kind === 'UNTIL' ? date : null
}

function exemptionText(until) {
  if (!until) {
    return ''
  }
  return until === NO_END ? 'tähtajatu' : 'kuni ' + formatDate(until)
}

// ISO dates compare as text; a typed year such as 0026 is out of range
function isSensibleDate(date) {
  return date >= FIRST_DATE && date <= LAST_DATE
}
