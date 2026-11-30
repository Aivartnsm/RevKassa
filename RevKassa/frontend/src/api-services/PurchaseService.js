import axios from 'axios'

export default {
  // { requestId, expectedTotalCents, paymentMethod: 'BALANCE' | 'CASH', lines: [{ productId, quantity }] }: 201 new, 200 = this requestId already recorded
  createPurchase(purchase) {
    return axios.post('/api/purchases', purchase)
  },
  undoPurchase(purchaseId) {
    return axios.post('/api/purchases/' + purchaseId + '/undo')
  }
}
