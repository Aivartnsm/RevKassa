import router from '@/router'

export default {
  // replace, not push: the back button must not lead to the previous member's page
  navigateToLogin() {
    return router.replace({ name: 'login' })
  }
}
