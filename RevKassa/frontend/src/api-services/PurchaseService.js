import axios from 'axios'
import { withMemberCity } from '@/utils/memberCity'

export default {
  // In the member's city. { requestId, expectedTotalCents, paymentMethod: 'BALANCE' | 'CASH', lines: [{ productId, quantity }] }: 201 new, 200 = this requestId already recorded
  createPurchase(purchase) {
    return axios.post('/api/purchases', purchase, { params: withMemberCity() })
  },
  undoPurchase(purchaseId) {
    return axios.post('/api/purchases/' + purchaseId + '/undo')
  }
}
