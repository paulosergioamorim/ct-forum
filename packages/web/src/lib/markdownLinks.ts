const ALLOWED_SCHEMES = ['http:', 'https:', 'mailto:']

/**
 * Only an absolute address with one of the three schemes the API accepts (AD-040, AD-042) is a
 * link. Anything else (`javascript:`, `data:`, `ftp:`, a relative path) is shown as plain text.
 */
export function isAllowedLink(href: string | undefined): href is string {
  if (!href) return false
  try {
    return ALLOWED_SCHEMES.includes(new URL(href).protocol)
  } catch {
    return false
  }
}
