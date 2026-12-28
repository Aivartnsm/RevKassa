import axios from 'axios'

export default {
  // { recipient, iban (no spaces), description, cityId, cityName } of the city whose balance is
  // paid; 404 (131) until an admin has set them, 403 (164) for an inactive city without a balance
  getPaymentDetails(cityId) {
    return axios.get('/api/payments/details', { params: { cityId: cityId } })
  },
  // The member reports a transfer to that city's account: { amountCents, reference } → PENDING payment
  reportPayment(payment, cityId) {
    return axios.post('/api/payments', payment, { params: { cityId: cityId } })
  },
  // Own payments with one status (PENDING, CONFIRMED, REJECTED), newest first
  getMyPayments(status) {
    return axios.get('/api/me/payments', { params: { status: status } })
  }
}
