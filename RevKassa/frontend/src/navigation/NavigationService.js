import router from '@/router'

// replace, not push: the back button must not lead to the previous page of a login or logout
export default {
  navigateToLogin() {
    return router.replace({ name: 'login' })
  },
  navigateToBuy() {
    return router.replace({ name: 'buy' })
  }
}
