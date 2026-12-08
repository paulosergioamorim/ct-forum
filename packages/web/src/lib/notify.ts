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

/**
 * A modal dialog makes everything outside it inert, so a toast above it can be read but not clicked
 * (its X). While the dialog is open the layer of the toasts lives inside it; the returned function
 * puts the layer back where it was and must run before the dialog leaves the page.
 */
export function carryToastsInto(dialog: HTMLDialogElement): () => void {
  const layer = document.getElementById(TOASTS_LAYER_ID)
  const origin = layer?.parentElement
  if (!layer || !origin) return () => {}
  dialog.append(layer)
  raise()
  return () => {
    origin.append(layer)
    raise()
  }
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
