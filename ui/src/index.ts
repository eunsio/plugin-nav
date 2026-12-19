import { definePlugin } from '@halo-dev/ui-shared'
import { markRaw } from 'vue'
import NavMenuIcon from './views/NavMenuIcon.vue'

export default definePlugin({
  components: {},
  routes: [
    {
      parentName: 'Root',
      route: {
        path: '/nav',
        name: 'NavAdmin',
        component: () => import('./views/NavAdminView.vue'),
        meta: {
          title: '网址导航',
          searchable: true,
          menu: {
            name: '网址导航',
            group: '工具',
            icon: markRaw(NavMenuIcon),
            priority: 0,
          },
        },
      },
    },
  ],
  extensionPoints: {},
})
