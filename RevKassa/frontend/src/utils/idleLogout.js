// Logs out after a period without touches, keys or scrolling. The server ends the session on its own clock
// (PIN 1 min, password 30 min); this timer makes the bar tablet return to the PIN keypad at the same moment instead
// of showing the previous member's name until someone taps.
const ACTIVITY_EVENTS = ['pointerdown', 'keydown', 'scroll', 'wheel', 'touchstart']
const LISTENER_OPTIONS = { capture: true, passive: true }

let timeoutMs = 0
let lastActivityAt = 0
let timerId = null
let expireCallback = null
let activityCallback = null

// Starts (or restarts) the timer. onActivity is optional and called on every activity, e.g. to keep the server
// session alive while someone is only tapping around on the page.
export function start(ms, onExpire, onActivity = null) {
  stop()
  timeoutMs = ms
  expireCallback = onExpire
  activityCallback = onActivity
  lastActivityAt = Date.now()
  ACTIVITY_EVENTS.forEach(eventName => window.addEventListener(eventName, handleActivity, LISTENER_OPTIONS))
  document.addEventListener('visibilitychange', handleVisibilityChange)
  scheduleExpiry()
}

export function stop() {
  clearTimeout(timerId)
  timerId = null
  if (expireCallback === null) {
    return
  }
  ACTIVITY_EVENTS.forEach(eventName => window.removeEventListener(eventName, handleActivity, LISTENER_OPTIONS))
  document.removeEventListener('visibilitychange', handleVisibilityChange)
  expireCallback = null
  activityCallback = null
}

function handleActivity() {
  lastActivityAt = Date.now()
  scheduleExpiry()
  if (activityCallback !== null) {
    activityCallback()
  }
}

// A sleeping tablet or a background tab may not run timers on time: check the clock when the page is shown again
function handleVisibilityChange() {
  if (document.visibilityState === 'visible') {
    expireIfIdle()
  }
}

function scheduleExpiry() {
  clearTimeout(timerId)
  timerId = setTimeout(expireIfIdle, Math.max(0, lastActivityAt + timeoutMs - Date.now()))
}

function expireIfIdle() {
  if (expireCallback === null) {
    return
  }
  if (Date.now() - lastActivityAt < timeoutMs) {
    scheduleExpiry()
    return
  }
  const onExpire = expireCallback
  stop()
  onExpire()
}
