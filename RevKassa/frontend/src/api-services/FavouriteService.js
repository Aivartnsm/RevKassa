import axios from 'axios'

export default {
  // { productIds } in the member's order; may include hidden products
  getFavourites() {
    return axios.get('/api/me/favourites')
  },
  // The whole list in the new order replaces the old one
  replaceFavourites(productIds) {
    return axios.put('/api/me/favourites', { productIds: productIds })
  }
}
