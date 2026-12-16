import { describeAttachment } from '@/api/generated/clients/describeAttachment'

/** Tells the API what each image shows; it must happen before the files go on a post. */
export async function describeAttachments(descriptions: { id: string; altText: string }[]): Promise<void> {
  await Promise.all(
    descriptions.map(({ id, altText }) =>
      describeAttachment({ path: { id }, body: { altText }, throwOnError: true }).unwrap(),
    ),
  )
}
