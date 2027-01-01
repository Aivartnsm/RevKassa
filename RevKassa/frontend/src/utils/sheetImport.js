import { formatDate, formatEuro, plural } from '@/utils/format'

// As the server's limit
export const MAX_FILE_BYTES = 5 * 1024 * 1024

// ---- problems ----

const PROBLEM_TEXTS = {
  ROW_UNREADABLE: ['Rida ei saa lugeda', 'Summa või kuupäev on vigane või puudub nimi. Paranda rida tabelis.'],
  NAME_REPEATED: ['Sama nimi on lehel "Andmed" mitu korda', 'Nende nõudeid ja laekumisi ei saa eristada. Paranda nimi tabelis.'],
  NOT_IN_REGISTER: ['Nime pole lehel "Andmed"', 'Neist saavad mitteaktiivsed liikmed. Kui nimi on lihtsalt valesti kirjas, paranda see enne tabelis.'],
  PAYER_MISSING: ['Laekumisel pole maksja nime', 'Laekumine imporditakse, maksja saab määrata Laekumiste lehel.'],
  DESCRIPTION_MISSING: ['Nõudel pole selgitust', 'Selgituseks saab "selgituseta".'],
  EMAIL_MISSING: ['E-post puudub', 'Liige imporditakse ilma e-postita, selle saab lisada Liikmete lehel.'],
  EMAIL_UNREADABLE: ['E-posti lahtris pole aadressi', 'Liige imporditakse ilma e-postita, selle saab lisada Liikmete lehel.'],
  EMAIL_SHARED: ['Mitmel inimesel on sama e-post', 'Nad kõik imporditakse ilma e-postita, selle saab lisada Liikmete lehel.'],
  EMAIL_TAKEN: ['E-post on juba kellegi teise kontol', 'Kui see on sama inimene, vali talle allpool see konto.'],
  LEVEL_UNKNOWN: ['Staatust pole liikmetasemete hulgas', 'Liige saab nimekirja esimese taseme, selle saab muuta Liikmete lehel.'],
  EXEMPTION_UNREADABLE: ['Vabastuse lõpp pole kuupäev', 'Liige imporditakse ilma vabastuseta, selle saab lisada Liikmete lehel.']
}

// [{ kind, blocking, title, hint, places }], the ones that stop the import first, otherwise in the order of the texts above
export function problemGroups(problems) {
  return Object.entries(PROBLEM_TEXTS)
    .map(([kind, [title, hint]]) => {
      const found = problems.filter(problem => problem.kind === kind)
      return { kind: kind, blocking: found.some(problem => problem.blocking), title: title, hint: hint, places: found.map(placeText) }
    })
    .filter(group => group.places.length > 0)
    .sort((first, second) => second.blocking - first.blocking)
}

// "Kask, Anu · Nõuded, rida 5"
function placeText(problem) {
  const place = problem.row === null ? problem.page : problem.page + ', rida ' + problem.row
  return [problem.registerName, place].filter(Boolean).join(' · ')
}

// ---- differences ----

const DIFFERENCE_LABELS = {
  CLAIM_REMAINING: 'Nõude jääk',
  CLAIM_STATUS: 'Nõude staatus',
  RECEIPT_UNUSED: 'Laekumise jääk',
  RECEIPT_STATUS: 'Laekumise staatus',
  OPEN_CLAIM: 'Lahtine nõue',
  SETTLED_CLAIM: 'Täidetud nõue',
  LISTED_DEBTOR: 'Võlgade nimekiri',
  BALANCE: 'Saldo',
  OPEN_CLAIM_COUNT: 'Lahtiste nõuete arv',
  MONTH_TOTALS: 'Valitud kuu summad',
  MONTH_CLAIM_NAME: 'Valitud kuu nõuete arv',
  MONTH_SOURCE: 'Valitud kuu allikas',
  RECENT_MONTH: 'Viimaste kuude tabel'
}

export function differenceLabel(difference) {
  return DIFFERENCE_LABELS[difference.kind] || difference.kind
}

// "Kask, Anu · Kommers · Nõuded, rida 5": only a claim or receipt of its own row has one
export function differencePlace(difference) {
  const page = difference.kind.startsWith('RECEIPT_') ? 'Laekumised' : 'Nõuded'
  return [difference.registerName, difference.label, difference.row === null ? '' : page + ', rida ' + difference.row].filter(Boolean).join(' · ')
}

// For SheetDifferencesTable
export function differenceRow(difference) {
  return { label: differenceLabel(difference), place: differencePlace(difference), sheet: difference.sheetValue, app: difference.appValue }
}

// ---- rows already in the app ----

// "Kask, Anu · nõue 15,00 € 01.09.2026 (Liikmemaks) · tabelis rida 2"
export function duplicateText(duplicate) {
  const description = duplicate.description ? ' (' + duplicate.description + ')' : ''
  return duplicate.registerName + ' · ' + (duplicate.claimId === null ? 'laekumine ' : 'nõue ') + formatEuro(duplicate.amountCents) + ' '
    + formatDate(duplicate.date) + description + ' · tabelis rida ' + duplicate.row
}

// ---- people ----
// What the admin changed: { registerName: { cityId, memberId } }, each only when it differs from the preview. memberId null = a new member

const CITY_REASON_TEXTS = {
  CONVENT: 'konvendi järgi',
  RESIDENCE: 'oletus: elukoha järgi',
  PAYMENTS: 'oletus: enim makseid',
  DEFAULT: 'oletus: midagi pole teada'
}

export const MEMBER_VIEWS = [
  { value: 'ALL', label: 'Kõik' },
  { value: 'GUESSED', label: 'Linn oletatud' },
  { value: 'MATCHED', label: 'Seotud kontoga' },
  { value: 'UNKNOWN', label: 'Registrist puudu' },
  { value: 'CHANGED', label: 'Muudetud' }
]

export function cityReasonText(member, choices) {
  return isCityChanged(member, choices) ? 'sinu valik' : CITY_REASON_TEXTS[member.cityReason]
}

export function chosenCityId(member, choices) {
  return isCityChanged(member, choices) ? choices[member.registerName].cityId : member.cityId
}

export function chosenMemberId(member, choices) {
  return isAccountChanged(member, choices) ? choices[member.registerName].memberId : member.memberId
}

export function isAccountChanged(member, choices) {
  return 'memberId' in (choices[member.registerName] || {})
}

function isCityChanged(member, choices) {
  return 'cityId' in (choices[member.registerName] || {})
}

// field: 'cityId' or 'memberId'. Back to what the preview had = no longer a change
export function withChoice(choices, member, field, value) {
  const choice = { ...choices[member.registerName], [field]: value }
  if (value === member[field]) {
    delete choice[field]
  }
  const changed = { ...choices, [member.registerName]: choice }
  if (Object.keys(choice).length === 0) {
    delete changed[member.registerName]
  }
  return changed
}

// After a corrected file: the changes of the people still in it, as far as they still are changes
export function keepChoices(choices, members) {
  return members.filter(member => member.registerName in choices).reduce((kept, member) =>
    Object.entries(choices[member.registerName]).reduce((result, [field, value]) => withChoice(result, member, field, value), kept), {})
}

// For the import: the server wants both the city and the account of everyone who was changed
export function importRequest(preview, choices) {
  return {
    fileHash: preview.fileHash,
    members: preview.members.filter(member => member.registerName in choices).map(member => ({
      registerName: member.registerName,
      cityId: chosenCityId(member, choices),
      memberId: chosenMemberId(member, choices)
    }))
  }
}

// The accounts that already get somebody's rows: one account cannot be two people
export function usedAccountIds(members, choices) {
  return members.map(member => chosenMemberId(member, choices)).filter(memberId => memberId !== null)
}

// The register name belongs to one person only, so the account that has it cannot be swapped for another one
export function holdsRegisterName(account, registerName) {
  const nameOfAccount = account && account.treasurer && account.treasurer.registerName
  return Boolean(nameOfAccount) && keyOf(nameOfAccount) === keyOf(registerName)
}

// They were looked for on the accounts the preview found; for a person moved to another account they no longer hold
export function duplicatesOnFoundAccounts(preview, choices) {
  const movedNames = preview.members.filter(member => isAccountChanged(member, choices)).map(member => keyOf(member.registerName))
  return preview.duplicates.filter(duplicate => !movedNames.includes(keyOf(duplicate.registerName)))
}

export function filterMembers(members, view, searchText, choices) {
  const searched = keyOf(searchText)
  return members.filter(member => isInView(member, view, choices) && keyOf(member.registerName).includes(searched))
}

// By what the preview guessed, so that a person does not vanish from the list while being changed
function isInView(member, view, choices) {
  switch (view) {
    case 'GUESSED':
      return member.cityReason !== 'CONVENT'
    case 'MATCHED':
      return member.memberId !== null || chosenMemberId(member, choices) !== null
    case 'UNKNOWN':
      return !member.inRegister
    case 'CHANGED':
      return member.registerName in choices
    default:
      return true
  }
}

// "ksv! · välja arvatud · 3 nõuet, 1 laekumine"
export function memberMeta(member) {
  return [member.levelName, member.resigned && 'välja arvatud', member.deceased && 'surnud', !member.inRegister && 'pole registris',
    plural(member.claimCount, 'nõue', 'nõuet') + ', ' + plural(member.receiptCount, 'laekumine', 'laekumist')].filter(Boolean).join(' · ')
}

// "309 liiget, 14140 nõuet ja 6905 laekumist"
export function countsText(memberCount, claimCount, receiptCount) {
  return plural(memberCount, 'liige', 'liiget') + ', ' + plural(claimCount, 'nõue', 'nõuet') + ' ja ' + plural(receiptCount, 'laekumine', 'laekumist')
}

function keyOf(text) {
  return text.trim().toLowerCase()
}
