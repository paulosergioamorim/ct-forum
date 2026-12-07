import { confirmAttachmentUpload } from './generated/clients/confirmAttachmentUpload'
import { requestAttachmentUpload } from './generated/clients/requestAttachmentUpload'

/**
 * `PUT` of the bytes to the presigned address. It is an `XMLHttpRequest` because `fetch` cannot report
 * how much of a request body was sent, and the row shows "enviando <n>%".
 */
function put(
  url: string,
  headers: Record<string, string>,
  body: Blob,
  onProgress: (percent: number) => void,
  signal: AbortSignal,
): Promise<void> {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest()
    xhr.open('PUT', url)
    for (const [name, value] of Object.entries(headers)) xhr.setRequestHeader(name, value)
    xhr.upload.onprogress = (event) => {
      if (event.lengthComputable) onProgress(Math.min(99, Math.floor((event.loaded / event.total) * 100)))
    }
    xhr.onload = () =>
      xhr.status >= 200 && xhr.status < 300 ? resolve() : reject(new Error(`put ${xhr.status}`))
    xhr.onerror = () => reject(new Error('put failed'))
    xhr.onabort = () => reject(new Error('put aborted'))
    signal.addEventListener('abort', () => xhr.abort(), { once: true })
    xhr.send(body)
  })
}

/** The three steps of one attachment: ask for the address, send the bytes, confirm. Answers its id. */
export async function uploadAttachment(
  file: { name: string; contentType: string; blob: Blob },
  onProgress: (percent: number) => void,
  signal: AbortSignal,
): Promise<string> {
  const target = await requestAttachmentUpload({
    body: { fileName: file.name, contentType: file.contentType, size: file.blob.size },
    signal,
    throwOnError: true,
  }).unwrap()
  await put(target.uploadUrl, target.uploadHeaders, file.blob, onProgress, signal)
  await confirmAttachmentUpload({ path: { id: target.id }, signal, throwOnError: true }).unwrap()
  return target.id
}
