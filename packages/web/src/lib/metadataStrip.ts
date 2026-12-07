/** An image of a type this module cleans, cut short or with a structure it cannot read. */
export class MetadataError extends Error {
  constructor(message: string) {
    super(message)
    this.name = 'MetadataError'
  }
}

export const UNREADABLE_IMAGE = 'Não foi possível ler a imagem para remover a localização.'

const fail = (what: string): never => {
  throw new MetadataError(what)
}

function concat(parts: Uint8Array[]): Uint8Array {
  const out = new Uint8Array(parts.reduce((sum, part) => sum + part.length, 0))
  let at = 0
  for (const part of parts) {
    out.set(part, at)
    at += part.length
  }
  return out
}

const ascii = (bytes: Uint8Array, at: number, length: number) =>
  String.fromCharCode(...bytes.subarray(at, at + length))

/**
 * The bytes of an image without the data that tells where and with what it was taken (EXIF, XMP, IPTC,
 * comments, text chunks). JPEG, PNG and WebP are cleaned; anything else goes as it is. An image of those
 * three types that is cut short or cannot be read throws `MetadataError`: it is never sent as it came.
 */
export function stripMetadata(bytes: Uint8Array, contentType: string): Uint8Array {
  if (contentType === 'image/jpeg') return stripJpeg(bytes)
  if (contentType === 'image/png') return stripPng(bytes)
  if (contentType === 'image/webp') return stripWebp(bytes)
  return bytes
}

// ---- JPEG ----------------------------------------------------------------------------------------

/** Orientation 2-8 from an EXIF payload (after "Exif\0\0"), or 1 when absent or unreadable. */
function orientationOf(tiff: Uint8Array): number {
  if (tiff.length < 8) return 1
  const view = new DataView(tiff.buffer, tiff.byteOffset, tiff.byteLength)
  const little = tiff[0] === 0x49 && tiff[1] === 0x49
  if (!little && !(tiff[0] === 0x4d && tiff[1] === 0x4d)) return 1
  const ifd = view.getUint32(4, little)
  if (ifd + 2 > tiff.length) return 1
  const count = view.getUint16(ifd, little)
  for (let i = 0; i < count; i++) {
    const entry = ifd + 2 + i * 12
    if (entry + 12 > tiff.length) return 1
    if (view.getUint16(entry, little) === 0x0112 && view.getUint16(entry + 2, little) === 3) {
      const value = view.getUint16(entry + 8, little)
      return value >= 2 && value <= 8 ? value : 1
    }
  }
  return 1
}

/** An APP1 segment holding only the orientation. */
function orientationSegment(orientation: number): Uint8Array {
  return new Uint8Array([
    0xff,
    0xe1,
    0x00,
    0x22,
    0x45,
    0x78,
    0x69,
    0x66,
    0x00,
    0x00, // marker, length, "Exif\0\0"
    0x4d,
    0x4d,
    0x00,
    0x2a,
    0x00,
    0x00,
    0x00,
    0x08, // big-endian TIFF header, IFD0 at 8
    0x00,
    0x01, // one entry
    0x01,
    0x12,
    0x00,
    0x03,
    0x00,
    0x00,
    0x00,
    0x01,
    0x00,
    orientation,
    0x00,
    0x00, // Orientation, SHORT
    0x00,
    0x00,
    0x00,
    0x00, // no next IFD
  ])
}

function stripJpeg(bytes: Uint8Array): Uint8Array {
  if (bytes.length < 4 || bytes[0] !== 0xff || bytes[1] !== 0xd8) return fail('not a JPEG')
  const out: Uint8Array[] = [bytes.subarray(0, 2)]
  let at = 2
  let exifSeen = false
  for (;;) {
    while (bytes[at] === 0xff && bytes[at + 1] === 0xff) at++ // fill bytes
    if (at + 2 > bytes.length || bytes[at] !== 0xff) return fail('JPEG segment expected')
    const marker = bytes[at + 1] as number
    if (marker === 0xd9) {
      out.push(bytes.subarray(at, at + 2))
      return concat(out)
    }
    if (marker === 0x01 || (marker >= 0xd0 && marker <= 0xd7)) {
      out.push(bytes.subarray(at, at + 2))
      at += 2
      continue
    }
    if (at + 4 > bytes.length) return fail('JPEG cut short')
    const length = ((bytes[at + 2] as number) << 8) | (bytes[at + 3] as number)
    const end = at + 2 + length
    if (length < 2 || end > bytes.length) return fail('JPEG segment past the end')
    const payload = bytes.subarray(at + 4, end)
    const isExif = marker === 0xe1 && ascii(payload, 0, 6) === 'Exif\0\0'
    const drop = marker === 0xe1 || marker === 0xed || marker === 0xfe
    if (isExif && !exifSeen) {
      exifSeen = true
      const orientation = orientationOf(payload.subarray(6))
      if (orientation > 1) out.push(orientationSegment(orientation))
    }
    if (!drop) out.push(bytes.subarray(at, end))
    at = end
    if (marker === 0xda) at = scanEnd(bytes, at, out)
  }
}

/** Copies the entropy-coded data after an SOS header up to the next real marker; answers where it is. */
function scanEnd(bytes: Uint8Array, from: number, out: Uint8Array[]): number {
  let at = from
  for (;;) {
    const found = bytes.indexOf(0xff, at)
    if (found < 0 || found + 1 >= bytes.length) return fail('JPEG has no end marker')
    const next = bytes[found + 1] as number
    if (next === 0x00 || (next >= 0xd0 && next <= 0xd7)) {
      at = found + 2
      continue
    }
    if (next === 0xff) {
      at = found + 1
      continue
    }
    out.push(bytes.subarray(from, found))
    return found
  }
}

// ---- PNG -----------------------------------------------------------------------------------------

const PNG_SIGNATURE = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]
const PNG_DROPPED = new Set(['eXIf', 'tEXt', 'zTXt', 'iTXt', 'tIME'])

function stripPng(bytes: Uint8Array): Uint8Array {
  if (bytes.length < 8 || PNG_SIGNATURE.some((byte, i) => bytes[i] !== byte)) return fail('not a PNG')
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength)
  const out: Uint8Array[] = [bytes.subarray(0, 8)]
  let at = 8
  while (at < bytes.length) {
    if (at + 12 > bytes.length) return fail('PNG chunk cut short')
    const length = view.getUint32(at)
    const end = at + 12 + length
    if (length > 0x7fffffff || end > bytes.length) return fail('PNG chunk past the end')
    const type = ascii(bytes, at + 4, 4)
    if (!PNG_DROPPED.has(type)) out.push(bytes.subarray(at, end))
    at = end
    if (type === 'IEND') return concat(out)
  }
  return fail('PNG has no IEND')
}

// ---- WebP ----------------------------------------------------------------------------------------

function stripWebp(bytes: Uint8Array): Uint8Array {
  if (bytes.length < 12 || ascii(bytes, 0, 4) !== 'RIFF' || ascii(bytes, 8, 4) !== 'WEBP')
    return fail('not a WebP')
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength)
  const end = view.getUint32(4, true) + 8
  if (end > bytes.length || end < 12) return fail('WebP cut short')
  const chunks: Uint8Array[] = []
  let at = 12
  while (at < end) {
    if (at + 8 > end) return fail('WebP chunk cut short')
    const size = view.getUint32(at + 4, true)
    const next = at + 8 + size + (size % 2)
    if (next > end) return fail('WebP chunk past the end')
    const type = ascii(bytes, at, 4)
    if (type !== 'EXIF' && type !== 'XMP ') {
      const chunk = bytes.slice(at, next)
      if (type === 'VP8X' && size >= 1) chunk[8] = (chunk[8] as number) & ~0x0c // XMP and EXIF flags
      chunks.push(chunk)
    }
    at = next
  }
  const body = concat(chunks)
  const out = new Uint8Array(12 + body.length)
  out.set(bytes.subarray(0, 12))
  out.set(body, 12)
  new DataView(out.buffer).setUint32(4, out.length - 8, true)
  return out
}
