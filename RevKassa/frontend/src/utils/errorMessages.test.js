import { describe, expect, it } from 'vitest'
import { CONNECTION_ERROR_MESSAGE, GENERIC_ERROR_MESSAGE, getErrorMessage, getErrorMessageFor } from './errorMessages'

describe('getErrorMessage', () => {
  it('knownCode_returnsEstonianText', () => {
    expect(getErrorMessage(111)).toBe('Vale PIN-kood.')
  })

  it('unknownCode_returnsGenericText', () => {
    expect(getErrorMessage(999)).toBe(GENERIC_ERROR_MESSAGE)
  })

  it('missingCode_returnsGenericText', () => {
    expect(getErrorMessage(undefined)).toBe(GENERIC_ERROR_MESSAGE)
  })
})

describe('getErrorMessageFor', () => {
  it('errorWithoutResponse_isConnectionError', () => {
    expect(getErrorMessageFor(new Error('Network Error'))).toBe(CONNECTION_ERROR_MESSAGE)
  })

  it('apiError_usesItsErrorCode', () => {
    expect(getErrorMessageFor({ response: { status: 403, data: { message: 'Account is not active.', errorCode: 112 } } }))
      .toBe('Konto ei ole aktiivne. Pöördu admini poole.')
  })

  it('responseWithoutBody_returnsGenericText', () => {
    expect(getErrorMessageFor({ response: { status: 502, data: '' } })).toBe(GENERIC_ERROR_MESSAGE)
  })
})
