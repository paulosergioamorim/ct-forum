import { toast } from 'sonner'

/** The id of the element that holds the toasts, which `Toaster` renders (a popover, see `raise`). */
export const TOASTS_LAYER_ID = 'toasts-layer'

/**
 * A modal `<dialog>` sits in the browser's top layer, above everything in the page, a toast too. The
 * layer of the toasts is a popover: opening it again puts it above the dialog that is open now.
 */
function raise() {
  const layer = document.getElementById(TOASTS_LAYER_ID)
  if (!layer?.showPopover) return
  if (layer.matches(':popover-open')) layer.hidePopover()
  layer.showPopover()
}

/** The only door to the toasts: a screen gives the sentence, never calls `toast` (AD-082). */
export const notify = {
  success: (sentence: string) => {
    toast.success(sentence)
    raise()
  },
  error: (sentence: string) => {
    toast.error(sentence)
    raise()
  },
}
