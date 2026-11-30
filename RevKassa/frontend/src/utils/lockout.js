// Texts for login lockouts (PIN on the bar tablet, later also password logins). The server decides everything:
// remainingAttempts comes with a 403, the Retry-After header and nextLockoutSeconds with a 429.
const SECONDS_IN_MINUTE = 60
const SECONDS_IN_HOUR = 3600
const SECONDS_IN_DAY = 86400

// "Veel 3 katset enne lukustust."
export function formatAttemptsLeft(remainingAttempts) {
  const attempts = remainingAttempts === 1 ? '1 katse' : remainingAttempts + ' katset'
  return 'Veel ' + attempts + ' enne lukustust.'
}

// Countdown: "0:42", "9:05", "1 h 05 min", "23 h 59 min"
export function formatTimeLeft(seconds) {
  if (seconds >= SECONDS_IN_HOUR) {
    const hours = Math.floor(seconds / SECONDS_IN_HOUR)
    const minutes = Math.floor((seconds % SECONDS_IN_HOUR) / SECONDS_IN_MINUTE)
    return hours + ' h ' + twoDigits(minutes) + ' min'
  }
  const minutes = Math.floor(seconds / SECONDS_IN_MINUTE)
  return minutes + ':' + twoDigits(seconds % SECONDS_IN_MINUTE)
}

// How long the next lockout lasts: "1 minutiks", "30 minutiks", "1 tunniks", "1 päevaks"
export function formatLockDuration(seconds) {
  if (seconds >= SECONDS_IN_DAY && seconds % SECONDS_IN_DAY === 0) {
    return seconds / SECONDS_IN_DAY + ' päevaks'
  }
  if (seconds >= SECONDS_IN_HOUR && seconds % SECONDS_IN_HOUR === 0) {
    return seconds / SECONDS_IN_HOUR + ' tunniks'
  }
  return Math.ceil(seconds / SECONDS_IN_MINUTE) + ' minutiks'
}

// Seconds from the Retry-After header of a 429 response (0 when missing)
export function getRetryAfterSeconds(error) {
  const retryAfter = Number(error.response.headers['retry-after'])
  return Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter : 0
}

function twoDigits(number) {
  return String(number).padStart(2, '0')
}
