import { toProblem } from '@/lib/problem'
import { MetadataError, UNREADABLE_IMAGE } from './metadataStrip'

export const MAX_FILES = 5
export const ACCEPTED_TYPES = [
  'image/jpeg',
  'image/png',
  'image/webp',
  'image/gif',
  'application/pdf',
  'video/mp4',
  'video/webm',
] as const

export const LOCATION_NOTICE =
  'Removemos a localização das imagens. Vídeos e PDFs são publicados como enviados: remova dados de localização antes.'
export const ONE_VIDEO_MESSAGE = 'Só 1 vídeo por post.'
export const PUT_FAILED = 'Falha no envio. Remova e tente de novo.'

export type RowState = 'uploading' | 'ready' | 'error'
export type Row = { state: RowState }

type Picked = { type: string }

/**
 * Which files of a pick get a row: only the ones that fit in the free places, in the order picked,
 * and no second video (one already listed, or earlier in the same pick). `videoRefused` tells the page
 * to show "Só 1 vídeo por post.". Rows with "erro" count toward the limit.
 */
export function admit<T extends Picked>(
  listed: readonly Picked[],
  picked: readonly T[],
): { accepted: T[]; videoRefused: boolean } {
  let free = MAX_FILES - listed.length
  let hasVideo = listed.some((file) => isVideo(file.type))
  let videoRefused = false
  const accepted: T[] = []
  for (const file of picked) {
    if (free <= 0) break
    if (isVideo(file.type)) {
      if (hasVideo) {
        videoRefused = true
        continue
      }
      hasVideo = true
    }
    accepted.push(file)
    free -= 1
  }
  return { accepted, videoRefused }
}

const isVideo = (type: string) => type.startsWith('video/')

/** "48 MB", "1,2 MB", "512 KB": one decimal from 1 MB, a decimal comma. */
export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`
  const mb = bytes / (1024 * 1024)
  return `${(mb >= 10 ? Math.round(mb) : Math.round(mb * 10) / 10).toString().replace('.', ',')} MB`
}

export function badgeOf(row: { state: RowState; pct: number }): string {
  if (row.state === 'ready') return 'enviado'
  if (row.state === 'uploading') return `enviando ${row.pct}%`
  return 'erro'
}

/** The sentence under a row whose upload failed at a step. */
export function uploadFailure(error: unknown): string {
  if (error instanceof MetadataError) return UNREADABLE_IMAGE
  const { status, code } = toProblem(error)
  if (status === 422 && code === 'attachment_type_not_allowed')
    return 'Tipo de arquivo não permitido (attachment_type_not_allowed).'
  if (status === 422 && code === 'attachment_too_large')
    return 'Arquivo grande demais para o seu tipo (attachment_too_large).'
  if (status === 422 && code === 'attachment_quota_exceeded')
    return 'Você atingiu o limite de armazenamento (attachment_quota_exceeded).'
  if (status === 422 && code === 'attachment_content_mismatch')
    return 'O arquivo não é do tipo informado (attachment_content_mismatch).'
  if (status === 409 && code === 'attachment_not_uploaded')
    return 'O envio não terminou (attachment_not_uploaded).'
  if (status === 429) return 'Muitos envios em pouco tempo. Tente de novo em instantes.'
  return PUT_FAILED
}

/** The `contentType` sent for a file: its own, or the one the API refuses by name. */
export function contentTypeOf(file: { type: string }): string {
  return file.type === '' ? 'application/octet-stream' : file.type
}
