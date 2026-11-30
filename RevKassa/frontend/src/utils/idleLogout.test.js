import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { start, stop } from './idleLogout'

const ONE_MINUTE = 60 * 1000

// Tests run in Node: window and document only need to dispatch events
let fakeDocument

beforeEach(() => {
  vi.useFakeTimers()
  fakeDocument = new EventTarget()
  fakeDocument.visibilityState = 'visible'
  vi.stubGlobal('window', new EventTarget())
  vi.stubGlobal('document', fakeDocument)
})

afterEach(() => {
  stop()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

function touch() {
  window.dispatchEvent(new Event('pointerdown'))
}

describe('idleLogout', () => {
  it('noActivity_expiresAfterTimeout', () => {
    const onExpire = vi.fn()
    start(ONE_MINUTE, onExpire)

    vi.advanceTimersByTime(ONE_MINUTE - 1)
    expect(onExpire).not.toHaveBeenCalled()

    vi.advanceTimersByTime(1)
    expect(onExpire).toHaveBeenCalledOnce()
  })

  it('activity_restartsTheTimeout', () => {
    const onExpire = vi.fn()
    start(ONE_MINUTE, onExpire)

    vi.advanceTimersByTime(50 * 1000)
    touch()
    vi.advanceTimersByTime(50 * 1000)

    expect(onExpire).not.toHaveBeenCalled()
    vi.advanceTimersByTime(10 * 1000)
    expect(onExpire).toHaveBeenCalledOnce()
  })

  it('keysAndScrolling_countAsActivity', () => {
    const onExpire = vi.fn()
    start(ONE_MINUTE, onExpire)

    vi.advanceTimersByTime(40 * 1000)
    window.dispatchEvent(new Event('keydown'))
    vi.advanceTimersByTime(40 * 1000)
    window.dispatchEvent(new Event('scroll'))
    vi.advanceTimersByTime(40 * 1000)

    expect(onExpire).not.toHaveBeenCalled()
  })

  it('passwordTimeout_isLonger', () => {
    const onExpire = vi.fn()
    start(30 * ONE_MINUTE, onExpire)

    vi.advanceTimersByTime(29 * ONE_MINUTE)
    expect(onExpire).not.toHaveBeenCalled()
    vi.advanceTimersByTime(ONE_MINUTE)
    expect(onExpire).toHaveBeenCalledOnce()
  })

  it('stop_preventsExpiry', () => {
    const onExpire = vi.fn()
    start(ONE_MINUTE, onExpire)

    stop()
    vi.advanceTimersByTime(2 * ONE_MINUTE)

    expect(onExpire).not.toHaveBeenCalled()
  })

  it('expiry_happensOnlyOnceAndStopsListening', () => {
    const onExpire = vi.fn()
    const onActivity = vi.fn()
    start(ONE_MINUTE, onExpire, onActivity)

    vi.advanceTimersByTime(ONE_MINUTE)
    touch()
    vi.advanceTimersByTime(2 * ONE_MINUTE)

    expect(onExpire).toHaveBeenCalledOnce()
    expect(onActivity).not.toHaveBeenCalled()
  })

  it('restart_replacesThePreviousTimer', () => {
    const firstOnExpire = vi.fn()
    const secondOnExpire = vi.fn()
    start(ONE_MINUTE, firstOnExpire)

    start(30 * ONE_MINUTE, secondOnExpire)
    vi.advanceTimersByTime(2 * ONE_MINUTE)

    expect(firstOnExpire).not.toHaveBeenCalled()
    expect(secondOnExpire).not.toHaveBeenCalled()
  })

  it('activity_callsOnActivity', () => {
    const onActivity = vi.fn()
    start(ONE_MINUTE, vi.fn(), onActivity)

    touch()

    expect(onActivity).toHaveBeenCalledOnce()
  })

  it('timerDelayedBySleep_expiresWhenPageIsShownAgain', () => {
    const onExpire = vi.fn()
    start(ONE_MINUTE, onExpire)
    // The tablet slept: the clock moved on but no timer fired
    vi.setSystemTime(Date.now() + 5 * ONE_MINUTE)

    fakeDocument.dispatchEvent(new Event('visibilitychange'))

    expect(onExpire).toHaveBeenCalledOnce()
  })

  it('pageShownAgainBeforeTimeout_doesNotExpire', () => {
    const onExpire = vi.fn()
    start(ONE_MINUTE, onExpire)
    vi.setSystemTime(Date.now() + 30 * 1000)

    fakeDocument.dispatchEvent(new Event('visibilitychange'))

    expect(onExpire).not.toHaveBeenCalled()
  })
})
