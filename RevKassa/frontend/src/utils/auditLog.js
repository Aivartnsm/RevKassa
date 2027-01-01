// Estonian text for the activity log (backend: AuditActionEnum, AuditCategoryEnum). A new action needs a line here;
// until then its code is shown as it is.
export const CATEGORY_LABELS = {
  AUTH: 'Sisselogimine',
  ORGANISATION: 'Ühingu andmed',
  MEMBER: 'Liikmed',
  BALANCE: 'Saldo',
  PAYMENT: 'Maksed',
  FEE: 'Liikmemaks',
  INVOICE: 'Arved',
  PRODUCT: 'Tooted',
  STOCK: 'Ladu',
  CASH: 'Kassa',
  EVENT: 'Üritused',
  LEVEL: 'Tasemed',
  DEVICE: 'Seadmed',
  VALVE: 'Valve',
  PURCHASE: 'Ostud',
  CITY: 'Linnad',
  ROLE: 'Rollid',
  CLAIM: 'Nõuded',
  RECEIPT: 'Laekumised'
}

const ACTION_LABELS = {
  LOGIN: 'Logis sisse',
  LOGIN_FAILED: 'Ebaõnnestunud sisselogimine',
  LOGOUT: 'Logis välja',
  PIN_CHANGED: 'Muutis PIN-koodi',
  PIN_RESET: 'Lähtestas PIN-koodi',
  PASSWORD_CHANGED: 'Muutis parooli',
  PASSWORD_SET: 'Määras parooli',
  PASSWORD_LINK_SENT: 'Saatis parooli lingi',
  ORGANISATION_UPDATED: 'Muutis ühingu andmeid',
  MEMBER_CREATED: 'Lisas liikme',
  MEMBER_UPDATED: 'Muutis liiget',
  BALANCE_ADJUSTED: 'Parandas saldot',
  PAYMENT_REPORTED: 'Teatas maksest',
  PAYMENT_CONFIRMED: 'Kinnitas makse',
  PAYMENT_REJECTED: 'Lükkas makse tagasi',
  PAYMENT_ENTERED: 'Sisestas makse',
  LEVEL_FEES_SAVED: 'Muutis liikmemakse',
  CLUB_FEE_SAVED: 'Muutis klubitasu',
  DUES_SETTINGS_SAVED: 'Muutis liikmemaksu summasid',
  MEMBERSHIP_CHARGED: 'Võttis kuutasu',
  MEMBERSHIP_CHARGE_WAIVED: 'Tühistas kuutasu',
  INVOICE_SENT: 'Saatis arve',
  PRODUCT_CREATED: 'Lisas toote',
  PRODUCT_UPDATED: 'Muutis toodet',
  PRODUCT_IMAGE_SAVED: 'Lisas toote pildi',
  PRODUCT_IMAGE_DELETED: 'Eemaldas toote pildi',
  LIBRARY_IMAGE_ADDED: 'Lisas pildi kogusse',
  LIBRARY_IMAGE_RENAMED: 'Muutis kogu pildi nime',
  LIBRARY_IMAGE_DELETED: 'Kustutas pildi kogust',
  DELIVERY_RECORDED: 'Sisestas tarne',
  STOCKTAKE_RECORDED: 'Tegi inventuuri',
  WRITE_OFF_RECORDED: 'Kandis maha',
  CASH_WITHDRAWN: 'Viis kassast panka',
  CASH_DEPOSITED: 'Pani kassasse juurde',
  CASH_COUNTED: 'Luges kassa üle',
  EVENT_CREATED: 'Lisas ürituse',
  EVENT_UPDATED: 'Muutis üritust',
  EVENT_PUBLISHED: 'Avaldas ürituse',
  EVENT_UNPUBLISHED: 'Võttis ürituse avaldamise tagasi',
  EVENT_FEES_UPDATED: 'Muutis ürituse tasusid',
  EVENT_PARTICIPANTS_ADDED: 'Lisas osalejaid',
  EVENT_SIGNED_UP: 'Registreerus üritusele',
  EVENT_FEES_CHARGED: 'Võttis ürituse tasud',
  EVENT_PARTICIPANT_FEE_CHANGED: 'Muutis osaleja tasu',
  EVENT_PARTICIPANT_REMOVED: 'Eemaldas osaleja',
  EVENT_CLOSED: 'Sulges ürituse',
  EVENT_CANCELLED: 'Tühistas ürituse',
  EVENT_BUDGET_LINE_ADDED: 'Lisas eelarverea',
  EVENT_BUDGET_LINE_UPDATED: 'Muutis eelarverida',
  EVENT_BUDGET_LINE_DELETED: 'Kustutas eelarverea',
  LEVEL_CREATED: 'Lisas taseme',
  LEVEL_UPDATED: 'Muutis taset',
  LEVEL_DELETED: 'Kustutas taseme',
  DEVICE_REGISTERED: 'Registreeris seadme',
  DEVICE_REVOKED: 'Tühistas seadme',
  VALVE_REPORTED: 'Salvestas valve kande',
  VALVE_LEVELS_SAVED: 'Muutis valve tasemeid',
  PURCHASE_MADE: 'Ostis',
  PURCHASE_UNDONE: 'Võttis ostu tagasi',
  CITY_CREATED: 'Lisas linna',
  CITY_UPDATED: 'Muutis linna',
  ROLE_CREATED: 'Lisas rolli',
  ROLE_UPDATED: 'Muutis rolli',
  ROLE_DELETED: 'Kustutas rolli',
  MEMBER_ROLES_SAVED: 'Muutis liikme rolle',
  SHEET_IMPORTED: 'Importis laekuri tabeli',
  SHEET_ROWS_TAKEN: 'Võttis laekuri tabelist ridu üle',
  SHEET_PARALLEL_USE_ENDED: 'Lõpetas laekuri tabeli paralleelse kasutuse',
  CLAIM_ADDED: 'Lisas nõude',
  CLAIM_UPDATED: 'Muutis nõuet',
  CLAIM_DELETED: 'Kustutas nõude',
  RECEIPT_ADDED: 'Lisas laekumise',
  RECEIPT_UPDATED: 'Muutis laekumist',
  RECEIPT_DELETED: 'Kustutas laekumise',
  RECEIPT_SOURCE_CREATED: 'Lisas laekumise allika',
  RECEIPT_SOURCE_UPDATED: 'Muutis laekumise allikat'
}

const LOGIN_METHOD_LABELS = { PIN: 'PIN', PASSWORD: 'parool' }

export function actionLabel(action) {
  return ACTION_LABELS[action] || action
}

export function categoryLabel(category) {
  return CATEGORY_LABELS[category] || category
}

// Nobody is the actor for the monthly fee job (the system) and for a failed login (unknown)
export function actorLabel(entry) {
  if (entry.actorName) {
    return entry.actorName
  }
  return entry.action === 'LOGIN_FAILED' ? 'Tundmatu' : 'Süsteem'
}

export function loginMethodLabel(loginMethod) {
  return loginMethod ? LOGIN_METHOD_LABELS[loginMethod] || loginMethod : ''
}
