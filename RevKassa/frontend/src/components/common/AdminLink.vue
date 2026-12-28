<template>
  <!-- A link to another admin page; plain text for a member whose roles do not open that page -->
  <router-link v-if="isAllowed" :to="to"><slot></slot></router-link>
  <span v-else><slot></slot></span>
</template>

<script>
import { canOpenRoute } from '@/utils/adminRights'

export default {
  name: 'AdminLink',
  props: {
    // A route location with a name
    to: {
      type: Object,
      required: true
    }
  },
  computed: {
    isAllowed() {
      return canOpenRoute(this.$router.resolve(this.to).meta)
    }
  }
}
</script>
