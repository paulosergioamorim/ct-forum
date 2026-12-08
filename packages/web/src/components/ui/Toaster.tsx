import { Toaster as Sonner } from 'sonner'
import { CloseIcon } from './icons'

const toast =
  'relative flex w-full items-center gap-2.5 border-2 border-foreground bg-card px-3.5 py-3 font-mono text-[13px] font-bold text-foreground shadow-2'

/** The one place that shows toasts, styled with the theme tokens so it follows the light and dark themes. */
export function Toaster() {
  return (
    <Sonner
      position="bottom-center"
      offset={{ bottom: 96 }}
      mobileOffset={{ bottom: 96 }}
      closeButton
      icons={{ close: <CloseIcon /> }}
      toastOptions={{
        unstyled: true,
        classNames: {
          toast,
          closeButton:
            'absolute top-1/2 right-2 left-auto flex size-8 -translate-y-1/2 cursor-pointer items-center justify-center border border-foreground bg-card text-foreground',
          success: 'bg-cat-5 text-cat-foreground',
          error: 'bg-forbidden text-cat-foreground',
        },
      }}
    />
  )
}
