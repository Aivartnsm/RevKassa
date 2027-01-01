// The admin pages a role can open (backend: AdminPageEnum), grouped and named like the admin menu. Cities, roles and the
// import are not here: those pages are only for ADMIN.
export const ADMIN_PAGE_GROUPS = [
  { key: 'ulevaade', label: 'Ülevaade', pages: [{ page: 'DASHBOARD', label: 'Ülevaade', routeName: 'admin-dashboard' }] },
  {
    key: 'finants',
    label: 'Finants',
    pages: [
      { page: 'PAYMENTS', label: 'Maksed', routeName: 'admin-payments' },
      { page: 'CLAIMS', label: 'Nõuded', routeName: 'admin-claims' },
      { page: 'RECEIPTS', label: 'Laekumised', routeName: 'admin-receipts' },
      { page: 'DEBTS', label: 'Võlad', routeName: 'admin-debts' },
      { page: 'MONTHLY_INCOME', label: 'Igakuised tulud', routeName: 'admin-monthly-income' },
      { page: 'CASH', label: 'Kassa', routeName: 'admin-cash' },
      { page: 'INVOICES', label: 'Arved', routeName: 'admin-invoices' },
      { page: 'FEES', label: 'Liikmemaks', routeName: 'admin-fees' },
      { page: 'REPORTS', label: 'Aruanne', routeName: 'admin-reports' }
    ]
  },
  {
    key: 'ollekassa',
    label: 'Õllekassa',
    pages: [
      { page: 'PRODUCTS', label: 'Tooted', routeName: 'admin-products' },
      { page: 'DELIVERY', label: 'Tarne', routeName: 'admin-delivery' },
      { page: 'STOCKTAKE', label: 'Inventuur', routeName: 'admin-stocktake' },
      { page: 'VALVE', label: 'Valve', routeName: 'admin-valve' },
      { page: 'IMAGE_LIBRARY', label: 'Pildikogu', routeName: 'admin-image-library' }
    ]
  },
  { key: 'uritused', label: 'Üritused', pages: [{ page: 'EVENTS', label: 'Üritused', routeName: 'admin-events' }] },
  { key: 'liikmed', label: 'Liikmed', pages: [{ page: 'MEMBERS', label: 'Liikmed', routeName: 'admin-members' }] },
  {
    key: 'susteem',
    label: 'Süsteem',
    pages: [
      { page: 'LOGS', label: 'Logid', routeName: 'admin-logs' },
      { page: 'DEVICES', label: 'Seadmed', routeName: 'admin-devices' }
    ]
  }
]

export const LEVEL_NONE = ''
export const LEVEL_VIEW = 'VIEW'
export const LEVEL_EDIT = 'EDIT'

const ALL_PAGES = ADMIN_PAGE_GROUPS.flatMap(group => group.pages)

// [{ page, level }] → { PAYMENTS: 'EDIT', CASH: '', ... } with every page, for the form
export function toPageLevels(permissions) {
  return Object.fromEntries(ALL_PAGES.map(({ page }) => {
    const permission = permissions.find(given => given.page === page)
    return [page, permission ? permission.level : LEVEL_NONE]
  }))
}

// The other way round; a closed page is left out
export function toPermissions(pageLevels) {
  return ALL_PAGES
    .filter(({ page }) => pageLevels[page] !== LEVEL_NONE)
    .map(({ page }) => ({ page: page, level: pageLevels[page] }))
}

// "Maksed, Kassa": the names of the pages with that level, in menu order
export function pageNames(permissions, level) {
  const pageLevels = toPageLevels(permissions)
  return ALL_PAGES.filter(({ page }) => pageLevels[page] === level).map(({ label }) => label).join(', ')
}
