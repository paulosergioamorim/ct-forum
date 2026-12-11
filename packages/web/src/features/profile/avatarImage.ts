/** The side of the photo that is sent, in pixels. */
export const AVATAR_SIDE = 512

/** The API takes a photo of at most 2 MiB (`requestAvatarUpload`). */
export const AVATAR_MAX_BYTES = 2 * 1024 * 1024

const ACCEPTED = ['image/jpeg', 'image/png', 'image/webp']

export const AVATAR_ACCEPT = ACCEPTED.join(',')

export const AVATAR_REFUSALS = {
  type: 'A foto precisa ser um JPEG, PNG ou WebP.',
  unreadable: 'Não foi possível ler a imagem.',
  tooBig: 'A foto ficou com mais de 2 MB. Escolha uma menor.',
} as const

export class AvatarError extends Error {
  constructor(readonly kind: keyof typeof AVATAR_REFUSALS) {
    super(AVATAR_REFUSALS[kind])
    this.name = 'AvatarError'
  }
}

export const isAvatarType = (type: string) => ACCEPTED.includes(type)

/** The middle square of an image: where it starts and how long its side is. */
export function middleSquare(width: number, height: number) {
  const side = Math.min(width, height)
  return { x: Math.floor((width - side) / 2), y: Math.floor((height - side) / 2), side }
}

/**
 * The photo to send: the middle square of the picked image at [AVATAR_SIDE] pixels, drawn again on a canvas
 * and encoded as JPEG. Drawing it again leaves out the EXIF and GPS of the original, and the browser applies
 * the orientation of the original while it decodes. Throws `AvatarError`.
 */
export async function prepareAvatar(file: Blob): Promise<Blob> {
  if (!isAvatarType(file.type)) throw new AvatarError('type')
  const image = await createImageBitmap(file, { imageOrientation: 'from-image' }).catch(() => {
    throw new AvatarError('unreadable')
  })
  const { x, y, side } = middleSquare(image.width, image.height)
  const canvas = document.createElement('canvas')
  canvas.width = AVATAR_SIDE
  canvas.height = AVATAR_SIDE
  const context = canvas.getContext('2d')
  // JPEG has no transparency: a transparent PNG or WebP would turn black
  if (context) context.fillStyle = '#ffffff'
  context?.fillRect(0, 0, AVATAR_SIDE, AVATAR_SIDE)
  context?.drawImage(image, x, y, side, side, 0, 0, AVATAR_SIDE, AVATAR_SIDE)
  image.close()
  const jpeg = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.9))
  if (!jpeg) throw new AvatarError('unreadable')
  if (jpeg.size > AVATAR_MAX_BYTES) throw new AvatarError('tooBig')
  return jpeg
}
