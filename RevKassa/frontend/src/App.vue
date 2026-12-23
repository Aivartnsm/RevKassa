<template>
  <div class="app" :class="layoutClass">
    <MemberNavigation v-if="$route.meta.member" />
    <AdminNavigation v-else-if="$route.meta.admin" />
    <router-view />
  </div>
</template>

<script>
import MeService from '@/api-services/MeService'
import AdminNavigation from '@/navigation/AdminNavigation.vue'
import MemberNavigation from '@/navigation/MemberNavigation.vue'
import { start as startIdleTimer, stop as stopIdleTimer } from '@/utils/idleLogout'
import { getSession, idleMinutesFor, logout, saveSession, SESSION_CHANGED_EVENT } from '@/utils/session'

const MILLIS_IN_MINUTE = 60 * 1000
// The server only sees requests, not taps. While someone is active, ask GET /api/me at most this often (a third of
// the timeout), so the server session lives as long as the timer here; it also keeps the header balance fresh.
const KEEP_ALIVE_SHARE = 3

export default {
  name: 'App',
  components: { AdminNavigation, MemberNavigation },
  data() {
    return {
      idleTimeoutMs: 0,
      lastKeepAliveAt: 0
    }
  },
  computed: {
    // The route's meta chooses the navigation; the class lays the page out around it
    layoutClass() {
      if (this.$route.meta.member) {
        return 'app--member'
      }
      return this.$route.meta.admin ? 'app--admin' : ''
    }
  },
  watch: {
    // A page change counts as activity too
    $route() {
      this.syncIdleTimer()
    }
  },
  methods: {
    // Runs while someone is logged in, with the timeout of their login method
    syncIdleTimer() {
      const session = getSession()
      if (session === null) {
        stopIdleTimer()
        return
      }
      this.idleTimeoutMs = idleMinutesFor(session, this.$route) * MILLIS_IN_MINUTE
      startIdleTimer(this.idleTimeoutMs, logout, this.keepServerSessionAlive)
    },
    keepServerSessionAlive() {
      const now = Date.now()
      if (now - this.lastKeepAliveAt < this.idleTimeoutMs / KEEP_ALIVE_SHARE) {
        return
      }
      this.lastKeepAliveAt = now
      // A 401 here (session already over) logs out through the interceptor; other failures can wait for the next try
      MeService.getMe()
        .then(response => saveSession(response.data))
        .catch(() => this.lastKeepAliveAt = 0)
    },
    handleSessionChanged() {
      this.syncIdleTimer()
    }
  },
  beforeMount() {
    window.addEventListener(SESSION_CHANGED_EVENT, this.handleSessionChanged)
    this.syncIdleTimer()
  },
  beforeUnmount() {
    window.removeEventListener(SESSION_CHANGED_EVENT, this.handleSessionChanged)
    stopIdleTimer()
  }
}
</script>

<style scoped>
.app--member {
  padding-bottom: calc(var(--tabbar-height) + env(safe-area-inset-bottom));
}

@media (min-width: 1024px) {
  .app--member {
    padding-bottom: 0;
  }
}

/* Admin desktop: the menu column on the left, the page beside it */
@media (min-width: 1024px) {
  .app--admin {
    display: flex;
    align-items: flex-start;
  }
}
</style>
