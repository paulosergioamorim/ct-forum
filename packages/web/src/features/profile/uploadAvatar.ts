import { confirmAvatarUpload } from '@/api/generated/clients/confirmAvatarUpload'
import { requestAvatarUpload } from '@/api/generated/clients/requestAvatarUpload'

/** The steps of a new photo: ask for the address, send the bytes straight to the storage, confirm. */
export async function uploadAvatar(photo: Blob): Promise<void> {
  const target = await requestAvatarUpload({
    body: { contentType: photo.type, size: photo.size },
    throwOnError: true,
  }).unwrap()
  const sent = await fetch(target.uploadUrl, { method: 'PUT', headers: target.uploadHeaders, body: photo })
  if (!sent.ok) throw new Error(`put ${sent.status}`)
  await confirmAvatarUpload({ throwOnError: true }).unwrap()
}
