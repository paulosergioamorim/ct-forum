import { Toaster as Sonner } from 'sonner'
import { TOASTS_LAYER_ID } from '@/lib/notify'
import { AlertIcon, CheckIcon, CloseIcon } from './icons'

const toast =
  'relative flex w-full items-center gap-2.5 rounded-md border border-border bg-card py-3 pr-12 pl-3.5 text-sm font-medium text-foreground shadow-2'

/**
 * The one place that shows toasts, styled with the theme tokens so it follows the light and dark themes.
 * It lives in a popover so `notify` can lift it above an open modal dialog.
 */
export function Toaster() {
  return (
    <div
      id={TOASTS_LAYER_ID}
      popover="manual"
      ref={(element) => {
        if (element && !element.matches(':popover-open')) element.showPopover?.()
      }}
      className="m-0 size-0 overflow-visible border-0 bg-transparent p-0"
    >
      <Sonner
        position="bottom-right"
        offset={{ bottom: 'var(--toast-bottom)', right: 24 }}
        mobileOffset={{ bottom: 'var(--toast-bottom)' }}
        closeButton
        icons={{ close: <CloseIcon />, success: <CheckIcon />, error: <AlertIcon /> }}
        toastOptions={{
          unstyled: true,
          classNames: {
            toast,
            closeButton:
              'absolute top-1/2 right-2 left-auto flex size-8 -translate-y-1/2 cursor-pointer items-center justify-center rounded-md text-muted-foreground hover:bg-hover hover:text-foreground',
            success: '[&_[data-icon]]:text-success',
            error: '[&_[data-icon]]:text-destructive',
          },
        }}
      />
    </div>
  )
}
