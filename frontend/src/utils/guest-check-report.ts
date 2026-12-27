import type {
  CombinationCheckRequest,
  CombinationCheckResult
} from '../types/api'

const STORAGE_KEY = 'dshr_guest_check_report_v1'

export interface GuestSelectedPlugin {
  id: number
  pluginId: number
  pluginName: string
  version: string
  packageVersion?: string | null
}

export interface GuestCheckReport {
  kind: 'GUEST_CHECK_REPORT'
  createdAt: string
  hostVersion: string
  request: CombinationCheckRequest
  selectedPlugins: GuestSelectedPlugin[]
  result: CombinationCheckResult & {
    recordId: null
  }
}

export function saveGuestCheckReport(
  report: GuestCheckReport
): void {
  if (report.result.recordId !== null) {
    throw new Error('访客报告不能包含持久化记录 ID')
  }

  sessionStorage.setItem(
    STORAGE_KEY,
    JSON.stringify(report)
  )
}

export function getGuestCheckReport(): GuestCheckReport | null {
  const raw = sessionStorage.getItem(STORAGE_KEY)

  if (!raw) {
    return null
  }

  try {
    const parsed = JSON.parse(raw) as GuestCheckReport

    if (
      parsed.kind !== 'GUEST_CHECK_REPORT' ||
      !parsed.result ||
      parsed.result.recordId !== null ||
      !Array.isArray(parsed.selectedPlugins) ||
      !parsed.request
    ) {
      return null
    }

    return parsed
  } catch {
    return null
  }
}

export function clearGuestCheckReport(): void {
  sessionStorage.removeItem(STORAGE_KEY)
}