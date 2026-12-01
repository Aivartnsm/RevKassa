import axios from 'axios'

export default {
  // { images: [{ imageId, name }], page, hasNext }, by name, 48 per page; search ignores case and accents
  getImages(search, page = 0) {
    const params = { page: page }
    if (search) {
      params.search = search
    }
    return axios.get('/api/admin/image-library', { params: params })
  },
  // One file → { imageId, name } (201); the name comes from the file name. Not a picture: 159
  addImage(file) {
    const data = new FormData()
    data.append('file', file, file.name)
    return axios.post('/api/admin/image-library', data)
  },
  renameImage(imageId, name) {
    return axios.put('/api/admin/image-library/' + imageId, { name: name })
  },
  // Products using the picture keep their own copy (204)
  deleteImage(imageId) {
    return axios.delete('/api/admin/image-library/' + imageId)
  },
  thumbnailUrl(imageId) {
    return '/api/admin/image-library/' + imageId + '/thumbnail'
  },
  // Copies the picture to the product → the product with its new imageVersion
  useForProduct(productId, imageId) {
    return axios.put('/api/admin/products/' + productId + '/image/from-library/' + imageId)
  }
}
