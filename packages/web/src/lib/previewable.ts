const PREVIEWABLE = ['image/jpeg', 'image/png', 'image/webp']

/** Whether an attachment of this type is shown as a picture; the rest stay a link. */
export function isPreviewable(contentType: string): boolean {
  return PREVIEWABLE.includes(contentType)
}
