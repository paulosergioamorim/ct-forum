import { QueryClient } from '@tanstack/react-query'

/** One client for the app: the provider reads it and so do the route loaders, which run outside React. */
export const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
