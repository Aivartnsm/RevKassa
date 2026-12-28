import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // All products including hidden ones, in sort order
  getProducts() {
    return axios.get('/api/admin/products', { params: withAdminCity() })
  },
  // { name, style, volumeMl, priceCents, costCents, lowStockThreshold, sortOrder, active }
  createProduct(product) {
    return axios.post('/api/admin/products', product, { params: withAdminCity() })
  },
  // Same fields plus the version that was loaded (409 if someone saved in between)
  updateProduct(productId, product) {
    return axios.put('/api/admin/products/' + productId, product)
  },
  // A picture Blob; the server shrinks it and answers with the product (new imageVersion, same version)
  saveImage(productId, picture) {
    const form = new FormData()
    form.append('file', picture, 'pilt')
    return axios.put('/api/admin/products/' + productId + '/image', form)
  },
  removeImage(productId) {
    return axios.delete('/api/admin/products/' + productId + '/image')
  }
}
