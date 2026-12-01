import { describe, expect, it } from 'vitest'
import { compareProducts, fitWithin, labelTextColor, longestWord, productImageUrl, PRODUCT_STATUS, productStatus, toProductUpdateRequest } from './products'

const product = { active: true, stockQty: 22, lowStockThreshold: 10 }

describe('productStatus', () => {
  it('enoughStock_isOk', () => {
    expect(productStatus(product)).toBe(PRODUCT_STATUS.OK)
  })

  it('stockAtThreshold_isLow', () => {
    expect(productStatus({ ...product, stockQty: 10 })).toBe(PRODUCT_STATUS.LOW)
  })

  it('zeroStock_isLow', () => {
    expect(productStatus({ ...product, stockQty: 0 })).toBe(PRODUCT_STATUS.LOW)
  })

  it('negativeStock_needsRecount', () => {
    expect(productStatus({ ...product, stockQty: -2 })).toBe(PRODUCT_STATUS.RECOUNT)
  })

  it('hiddenProduct_isHiddenWhateverTheStock', () => {
    expect(productStatus({ ...product, active: false, stockQty: -2 })).toBe(PRODUCT_STATUS.HIDDEN)
  })
})

describe('compareProducts', () => {
  it('sortsBySortOrderThenNameThenId', () => {
    const products = [
      { id: 3, name: 'Õllenaut', sortOrder: 2 },
      { id: 2, name: 'Saku', sortOrder: 1 },
      { id: 1, name: 'A. Le Coq', sortOrder: 2 },
      { id: 4, name: 'A. Le Coq', sortOrder: 2 }
    ]

    expect([...products].sort(compareProducts).map(product => product.id)).toEqual([2, 1, 4, 3])
  })
})

describe('toProductUpdateRequest', () => {
  const loaded = {
    id: 5, name: 'Saku', style: 'Lager', volumeMl: 500, priceCents: 250, costCents: null, stockQty: 22,
    lowStockThreshold: 10, sortOrder: 1, active: true, shape: 'BOTTLE', labelColor: '#2D56A8', imageVersion: 3,
    createdAt: 'x', updatedAt: 'y', version: 7
  }

  // Shape and label colour go along too: a quick change (e.g. hiding) must not wipe the colour
  it('keepsEditableFieldsAndVersionOnly', () => {
    expect(toProductUpdateRequest(loaded)).toEqual({
      name: 'Saku', style: 'Lager', volumeMl: 500, priceCents: 250, costCents: null, lowStockThreshold: 10,
      sortOrder: 1, active: true, shape: 'BOTTLE', labelColor: '#2D56A8', version: 7
    })
  })

  it('changesOverrideFields', () => {
    expect(toProductUpdateRequest(loaded, { active: false }).active).toBe(false)
  })
})

describe('productImageUrl', () => {
  it('noPicture_isNull', () => {
    expect(productImageUrl({ id: 3, imageVersion: null })).toBeNull()
    expect(productImageUrl({ id: 3 })).toBeNull()
  })

  it('carriesTheVersion', () => {
    expect(productImageUrl({ id: 3, imageVersion: 2 })).toBe('/api/products/3/image?v=2')
  })
})

describe('fitWithin', () => {
  it('shrinksTheLongestSide', () => {
    expect(fitWithin(4000, 3000, 1024)).toEqual({ width: 1024, height: 768 })
    expect(fitWithin(1000, 2000, 1024)).toEqual({ width: 512, height: 1024 })
  })

  it('neverEnlarges', () => {
    expect(fitWithin(300, 200, 1024)).toEqual({ width: 300, height: 200 })
  })
})

describe('labelTextColor', () => {
  it('darkLabel_getsWhiteText', () => {
    expect(labelTextColor('#2D56A8')).toBe('#FFFFFF')
    expect(labelTextColor('#3A2E52')).toBe('#FFFFFF')
  })

  it('lightLabel_getsDarkText', () => {
    expect(labelTextColor('#E9E2D0')).toBe('#141917')
    expect(labelTextColor('#C9A24A')).toBe('#141917')
  })

  it('noOrInvalidColour_usesTheGreyLabel', () => {
    expect(labelTextColor(null)).toBe('#FFFFFF')
    expect(labelTextColor('red')).toBe('#FFFFFF')
  })
})

describe('longestWord', () => {
  it('picksTheLongestWord_ignoringPunctuation', () => {
    expect(longestWord('A. Le Coq Premium')).toBe('Premium')
    expect(longestWord('Põhjala Öö')).toBe('Põhjala')
    expect(longestWord('')).toBe('')
    expect(longestWord(null)).toBe('')
  })
})
