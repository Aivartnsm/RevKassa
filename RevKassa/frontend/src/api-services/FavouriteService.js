import axios from 'axios'
import { withMemberCity } from '@/utils/memberCity'

export default {
  // Each city has its own list: { productIds } in the member's order; may include hidden products
  getFavourites() {
    return axios.get('/api/me/favourites', { params: withMemberCity() })
  },
  // The whole list in the new order replaces the old one
  replaceFavourites(productIds) {
    return axios.put('/api/me/favourites', { productIds: productIds }, { params: withMemberCity() })
  }
}
