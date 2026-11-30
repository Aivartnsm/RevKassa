import axios from 'axios'

export default {
  // { recipient, iban (no spaces), description }; 404 (131) until an admin has set them
  getPaymentDetails() {
    return axios.get('/api/payments/details')
  },
  // The member reports a transfer: { amountCents, reference } → PENDING payment
  reportPayment(payment) {
    return axios.post('/api/payments', payment)
  },
  // Own payments with one status (PENDING, CONFIRMED, REJECTED), newest first
  getMyPayments(status) {
    return axios.get('/api/me/payments', { params: { status: status } })
  }
}
