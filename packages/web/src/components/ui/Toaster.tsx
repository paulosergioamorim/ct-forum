import { Toaster as Sonner } from 'sonner'

const toast =
  'flex w-full items-center gap-2.5 border-2 border-foreground bg-card px-3.5 py-3 font-mono text-[13px] font-bold text-foreground shadow-2'

/** The one place that shows toasts, styled with the theme tokens so it follows the light and dark themes. */
export function Toaster() {
  return (
    <Sonner
      position="bottom-center"
      offset={{ bottom: 96 }}
      mobileOffset={{ bottom: 96 }}
      toastOptions={{
        unstyled: true,
        classNames: {
          toast,
          success: 'bg-cat-5 text-cat-foreground',
          error: 'bg-forbidden text-cat-foreground',
        },
      }}
    />
  )
}
