import { toast } from 'sonner'

/** The only door to the toasts: a screen gives the sentence, never calls `toast` (AD-082). */
export const notify = {
  success: (sentence: string) => toast.success(sentence),
  error: (sentence: string) => toast.error(sentence),
}
