import { expect, test } from 'vitest'
import { MetadataError, stripMetadata } from './metadataStrip'

const text = (s: string) => [...s].map((c) => c.charCodeAt(0))
const bytes = (...parts: (number[] | Uint8Array)[]) => new Uint8Array(parts.flatMap((p) => [...p]))
const has = (haystack: Uint8Array, needle: string) =>
  Buffer.from(haystack).includes(Buffer.from(needle, 'latin1'))

// ---- JPEG builders
const seg = (marker: number, payload: number[]) => [
  0xff,
  marker,
  (payload.length + 2) >> 8,
  (payload.length + 2) & 255,
  ...payload,
]
const SCAN = [0x12, 0x34, 0xff, 0x00, 0x56] // entropy-coded data with a stuffed 0xFF
const sos = seg(0xda, [0x01, 0x01, 0x00, 0x00, 0x3f, 0x00])
/** EXIF with GPS-looking text and an orientation entry, big-endian. */
function exif(orientation: number | null, junk = 'GPSLatitude') {
  const entries =
    orientation === null
      ? []
      : [0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, orientation, 0x00, 0x00]
  return seg(0xe1, [
    ...text('Exif\0\0'),
    0x4d,
    0x4d,
    0x00,
    0x2a,
    0,
    0,
    0,
    8,
    0,
    orientation === null ? 0 : 1,
    ...entries,
    0,
    0,
    0,
    0,
    ...text(junk),
  ])
}
const jfif = seg(0xe0, [...text('JFIF\0'), 1, 1, 0, 0, 1, 0, 1, 0, 0])
const dqt = seg(0xdb, [0, 1, 2, 3])
const jpeg = (...middle: number[][]) => bytes([0xff, 0xd8], ...middle, sos, SCAN, [0xff, 0xd9])

test('criterion 24 - a JPEG with GPS and orientation 6 loses the GPS and keeps the orientation and the scan', () => {
  const out = stripMetadata(jpeg(jfif, exif(6), dqt), 'image/jpeg')
  expect(has(out, 'GPSLatitude')).toBe(false)
  expect(has(out, 'Exif')).toBe(true)
  // orientation entry survives: tag 0x0112, SHORT, value 6
  expect(
    Buffer.from(out).includes(Buffer.from([0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, 0x06])),
  ).toBe(true)
  expect(Buffer.from(out).includes(Buffer.from([...sos, ...SCAN, 0xff, 0xd9]))).toBe(true)
  expect(Buffer.from(out).includes(Buffer.from(dqt))).toBe(true)
})

test('criterion 24 - a JPEG with orientation 1 and GPS has no EXIF segment at all', () => {
  const out = stripMetadata(jpeg(jfif, exif(1), dqt), 'image/jpeg')
  expect(has(out, 'Exif')).toBe(false)
  expect(has(out, 'GPSLatitude')).toBe(false)
  expect(out).toEqual(jpeg(jfif, dqt))
})

test('criterion 24 - a JPEG with no metadata comes out with the same bytes', () => {
  const clean = jpeg(jfif, dqt)
  expect(stripMetadata(clean, 'image/jpeg')).toEqual(clean)
})

test('criterion 24 - XMP, IPTC and comment segments are removed, ICC and the rest stay', () => {
  const xmp = seg(0xe1, [...text('http://ns.adobe.com/xap/1.0/\0'), ...text('<x:xmpmeta>autor</x:xmpmeta>')])
  const iptc = seg(0xed, [...text('Photoshop 3.0\0'), ...text('IPTCsegredo')])
  const comment = seg(0xfe, text('feito no iphone da maria'))
  const icc = seg(0xe2, [...text('ICC_PROFILE\0'), 1, 1, 9, 9])
  const out = stripMetadata(jpeg(jfif, xmp, iptc, comment, icc, dqt), 'image/jpeg')
  expect(has(out, 'autor')).toBe(false)
  expect(has(out, 'IPTCsegredo')).toBe(false)
  expect(has(out, 'iphone')).toBe(false)
  expect(has(out, 'ICC_PROFILE')).toBe(true)
  expect(out).toEqual(jpeg(jfif, icc, dqt))
})

test('criterion 24 - a second scan (progressive) and its restart markers are kept', () => {
  const two = bytes([0xff, 0xd8], jfif, sos, [0x01, 0xff, 0xd0, 0x02], dqt, sos, SCAN, [0xff, 0xd9])
  expect(stripMetadata(two, 'image/jpeg')).toEqual(two)
})

test('criterion 28 - a JPEG with no end marker is an error', () => {
  const cut = bytes([0xff, 0xd8], jfif, sos, SCAN)
  expect(() => stripMetadata(cut, 'image/jpeg')).toThrow(MetadataError)
  expect(() => stripMetadata(bytes([0xff, 0xd8], jfif.slice(0, 6)), 'image/jpeg')).toThrow(MetadataError)
})

test('criterion 28 - a text file with a jpg name is an error', () => {
  expect(() => stripMetadata(bytes(text('isto não é uma imagem')), 'image/jpeg')).toThrow(MetadataError)
})

// ---- PNG builders
const chunk = (type: string, data: number[]) => [
  (data.length >> 24) & 255,
  (data.length >> 16) & 255,
  (data.length >> 8) & 255,
  data.length & 255,
  ...text(type),
  ...data,
  0xaa,
  0xbb,
  0xcc,
  0xdd,
]
const SIGNATURE = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]
const ihdr = chunk('IHDR', [0, 0, 0, 1, 0, 0, 0, 1, 8, 2, 0, 0, 0])
const idat = chunk('IDAT', [1, 2, 3])
const iend = chunk('IEND', [])

test('criterion 25 - a PNG loses eXIf, tEXt, zTXt, iTXt and tIME and keeps every other chunk', () => {
  const dirty = bytes(
    SIGNATURE,
    ihdr,
    chunk('eXIf', text('GPSLatitude')),
    chunk('tEXt', text('Author\0maria')),
    chunk('zTXt', text('x')),
    chunk('iTXt', text('y')),
    chunk('tIME', [0, 0, 0, 0, 0, 0, 0]),
    chunk('gAMA', [0, 0, 0, 1]),
    idat,
    iend,
  )
  const out = stripMetadata(dirty, 'image/png')
  expect(out).toEqual(bytes(SIGNATURE, ihdr, chunk('gAMA', [0, 0, 0, 1]), idat, iend))
})

test('criterion 28 - a PNG with a chunk length past the end of the file is an error', () => {
  const broken = bytes(SIGNATURE, ihdr, [0x00, 0x10, 0x00, 0x00], text('IDAT'), [1, 2, 3])
  expect(() => stripMetadata(broken, 'image/png')).toThrow(MetadataError)
  expect(() => stripMetadata(bytes(SIGNATURE, ihdr, idat), 'image/png')).toThrow(MetadataError) // no IEND
})

// ---- WebP builders
const le = (n: number) => [n & 255, (n >> 8) & 255, (n >> 16) & 255, (n >> 24) & 255]
const wchunk = (type: string, data: number[]) => [
  ...text(type),
  ...le(data.length),
  ...data,
  ...(data.length % 2 ? [0] : []),
]
const webp = (...chunks: number[][]) => {
  const body = chunks.flat()
  return bytes(text('RIFF'), le(body.length + 4), text('WEBP'), body)
}

test('criterion 26 - a WebP with only VP8 comes out with the same bytes', () => {
  const plain = webp(wchunk('VP8 ', [1, 2, 3, 4, 5]))
  expect(stripMetadata(plain, 'image/webp')).toEqual(plain)
})

test('criterion 26 - EXIF and XMP are removed, the VP8X flags cleared and the RIFF size corrected', () => {
  const flags = 0x08 | 0x04 | 0x10 // EXIF, XMP and alpha
  const dirty = webp(
    wchunk('VP8X', [flags, 0, 0, 0, 0, 0, 0, 0, 0, 0]),
    wchunk('VP8 ', [1, 2, 3]),
    wchunk('EXIF', text('GPSLatitude')),
    wchunk('XMP ', text('<x/>')),
  )
  const out = stripMetadata(dirty, 'image/webp')
  expect(has(out, 'GPSLatitude')).toBe(false)
  expect(has(out, 'EXIF')).toBe(false)
  expect(has(out, 'XMP ')).toBe(false)
  expect(out[20]).toBe(0x10) // only alpha is left
  expect(new DataView(out.buffer, out.byteOffset).getUint32(4, true)).toBe(out.length - 8)
  expect(out).toEqual(webp(wchunk('VP8X', [0x10, 0, 0, 0, 0, 0, 0, 0, 0, 0]), wchunk('VP8 ', [1, 2, 3])))
})

test('criterion 28 - a cut WebP is an error', () => {
  const whole = webp(wchunk('VP8 ', [1, 2, 3, 4, 5, 6]))
  expect(() => stripMetadata(whole.slice(0, whole.length - 3), 'image/webp')).toThrow(MetadataError)
  expect(() => stripMetadata(bytes(text('RIFF'), le(100), text('WEBP')), 'image/webp')).toThrow(MetadataError)
})

test('criterion 27 - GIF, PDF and video go as they are', () => {
  const data = bytes(text('GIF89a'), [1, 2, 3])
  expect(stripMetadata(data, 'image/gif')).toBe(data)
  expect(stripMetadata(data, 'application/pdf')).toBe(data)
  expect(stripMetadata(data, 'video/mp4')).toBe(data)
})
