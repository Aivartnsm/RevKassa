// Window events between parts of the app that do not share a parent

// A payment was confirmed or rejected: the admin menu counts the pending ones again
export const PAYMENTS_CHANGED_EVENT = 'revkassa-payments-changed'

// A city was added, renamed or (de)activated: the admin menu loads its city list again
export const CITIES_CHANGED_EVENT = 'revkassa-cities-changed'
