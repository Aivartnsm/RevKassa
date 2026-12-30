import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'

const HTTP_CONFLICT = 409
const INVALID_DATA_IN_FIELDS = 103
const EMAIL_TAKEN = 133
const LAST_ADMIN = 134
const EMAIL_MISSING = 168
const REGISTER_NAME_TAKEN = 169

// What to show after a failed create or update: { isConflict, field, message }
export function memberErrorFor(error) {
  if (!error.response) {
    return { isConflict: false, field: '', message: getErrorMessageFor(error) }
  }
  if (error.response.status === HTTP_CONFLICT) {
    return { isConflict: true, field: '', message: 'Keegi muutis liiget vahepeal. Laadi uuesti ja tee muudatus siis.' }
  }
  const apiError = error.response.data || {}
  if (apiError.errorCode === EMAIL_TAKEN) {
    return { isConflict: false, field: 'email', message: 'See e-post on juba teisel liikmel.' }
  }
  if (apiError.errorCode === LAST_ADMIN) {
    return { isConflict: false, field: '', message: 'Vähemalt üks aktiivne admin peab jääma.' }
  }
  if (apiError.errorCode === EMAIL_MISSING) {
    return { isConflict: false, field: 'email', message: 'Adminil peab e-post olema: muidu ei saa ta sisse logida.' }
  }
  if (apiError.errorCode === REGISTER_NAME_TAKEN) {
    return { isConflict: false, field: 'registerName', message: 'See nimi registris on juba teisel liikmel.' }
  }
  if (apiError.errorCode === INVALID_DATA_IN_FIELDS && apiError.fieldErrors && apiError.fieldErrors.email) {
    return { isConflict: false, field: 'email', message: 'Kontrolli e-posti aadressi.' }
  }
  return { isConflict: false, field: '', message: getErrorMessage(apiError.errorCode) }
}

export const ROLE_LABELS = { MEMBER: 'Liige', ADMIN: 'Admin' }

// "2 × Saku Originaal, 1 × Õllenaut IPA"
export function purchaseLinesText(lines) {
  return lines.map(line => line.quantity + ' × ' + line.name).join(', ')
}
