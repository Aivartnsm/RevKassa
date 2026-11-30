import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  addOne, basketItemCount, basketLines, basketTotalCents, clearBasket, getBasket, getLastPurchase, keepOnly,
  saveLastPurchase, setQuantity, undoMillisLeft
} from './basket'

function createMemoryStorage() {
  const items = new Map()
  return {
    getItem: key => (items.has(key) ? items.get(key) : null),
    setItem: (key, value) => items.set(key, String(value)),
    removeItem: key => items.delete(key),
    clear: () => items.clear()
  }
}

const saku = { id: 1, name: 'Saku Originaal', priceCents: 250 }
const ipa = { id: 4, name: 'Õllenaut IPA', priceCents: 450 }

beforeEach(() => {
  vi.stubGlobal('sessionStorage', createMemoryStorage())
})

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('basket', () => {
  it('emptyBasket_hasNoLinesAndNoRequestId', () => {
    expect(getBasket()).toEqual({ lines: {}, requestId: null })
  })

  it('addOne_countsUp', () => {
    addOne(1)
    addOne(1)
    addOne(4)

    expect(getBasket().lines).toEqual({ 1: 2, 4: 1 })
  })

  it('requestId_staysTheSameForTheWholeBasket', () => {
    const first = addOne(1).requestId
    setQuantity(1, 5)
    addOne(4)

    expect(first).toMatch(/^[0-9a-f-]{36}$/)
    expect(getBasket().requestId).toBe(first)
  })

  it('clearBasket_givesTheNextBasketANewRequestId', () => {
    const first = addOne(1).requestId
    clearBasket()

    expect(getBasket().lines).toEqual({})
    expect(addOne(1).requestId).not.toBe(first)
  })

  it('quantityZero_removesTheLine', () => {
    addOne(1)
    setQuantity(1, 0)

    expect(getBasket().lines).toEqual({})
  })

  it('quantity_isLimitedTo99', () => {
    setQuantity(1, 150)

    expect(getBasket().lines[1]).toBe(99)
  })

  it('keepOnly_dropsHiddenProducts', () => {
    addOne(1)
    addOne(4)

    keepOnly([4])

    expect(getBasket().lines).toEqual({ 4: 1 })
  })
})

describe('basketLines', () => {
  it('linesFollowProductOrderWithTotals', () => {
    setQuantity(4, 1)
    setQuantity(1, 2)

    const lines = basketLines(getBasket(), [saku, ipa])

    expect(lines.map(line => [line.product.id, line.quantity, line.lineTotalCents])).toEqual([[1, 2, 500], [4, 1, 450]])
    expect(basketTotalCents(lines)).toBe(950)
    expect(basketItemCount(lines)).toBe(3)
  })

  it('productNotLoaded_isLeftOut', () => {
    setQuantity(9, 1)

    expect(basketLines(getBasket(), [saku])).toEqual([])
  })
})

describe('lastPurchase', () => {
  it('isSavedWithTheLocalArrivalTime', () => {
    vi.useFakeTimers()
    vi.setSystemTime(new Date('2026-12-01T18:00:00Z'))

    saveLastPurchase({ purchaseId: 7, totalCents: 500 })

    expect(getLastPurchase()).toEqual({ purchaseId: 7, totalCents: 500, receivedAt: Date.parse('2026-12-01T18:00:00Z') })
    vi.useRealTimers()
  })
})

describe('undoMillisLeft', () => {
  // Server: created 18:00:00, undoable until 18:10:00. The tablet clock is an hour wrong, which must not matter.
  const purchase = {
    createdAt: '2026-12-01T20:00:00+02:00',
    undoableUntil: '2026-12-01T20:10:00+02:00',
    receivedAt: Date.parse('2026-12-01T19:00:00Z')
  }

  it('rightAfterThePurchase_isTheWholeWindow', () => {
    expect(undoMillisLeft(purchase, purchase.receivedAt)).toBe(10 * 60 * 1000)
  })

  it('countsDownWithLocalTimeSinceArrival', () => {
    expect(undoMillisLeft(purchase, purchase.receivedAt + 9 * 60 * 1000)).toBe(60 * 1000)
  })

  it('afterTheWindow_isZero', () => {
    expect(undoMillisLeft(purchase, purchase.receivedAt + 11 * 60 * 1000)).toBe(0)
  })
})
