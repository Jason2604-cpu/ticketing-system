import { useAuth } from '../../auth/useAuth'

/**
 * Where the asset screens live for whoever is signed in. Staff work company-first under
 * /admin/assets; a Company Admin has exactly one register, their own, under /assets. The pages
 * are shared, so every link they draw goes through here rather than hard-coding a portal.
 */
export function useAssetPaths() {
  const { user, hasRole } = useAuth()
  const client = hasRole('CUSTOMER_ADMIN', 'CUSTOMER')
  return {
    client,
    /** The customer's own company, when signed in on the customer side. */
    ownCompanyId: client ? user?.companyId : undefined,
    ownCompanyName: client ? user?.companyName : undefined,
    register: (companyId: number, tab?: 'groups') =>
      (client ? '/assets' : `/admin/assets/company/${companyId}`) + (tab ? `?tab=${tab}` : ''),
    asset: (id: number) => (client ? `/assets/${id}` : `/admin/assets/${id}`),
    group: (id: number) => (client ? `/assets/groups/${id}` : `/admin/assets/groups/${id}`),
  }
}
