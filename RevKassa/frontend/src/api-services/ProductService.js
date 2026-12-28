import axios from 'axios'
import { withMemberCity } from '@/utils/memberCity'

export default {
  // The member's city's products for sale in sort order: { id, name, style, volumeMl, priceCents, stockQty }
  getProducts() {
    return axios.get('/api/products', { params: withMemberCity() })
  }
}
