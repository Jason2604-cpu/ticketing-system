import { api } from '../lib/api'
import type { SystemSettings } from '../types'

/** Install-wide settings: anyone signed in may read them, only an Administrator may change them. */
export const settingsApi = {
  get: () => api.get<SystemSettings>('/settings'),
  update: (body: SystemSettings) => api.put<SystemSettings>('/settings', body),
}
