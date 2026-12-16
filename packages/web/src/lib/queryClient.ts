import { QueryClient } from '@tanstack/react-query'

/*
 * One client for the app: the provider reads it and so do the route loaders, which run outside React. Data stays fresh
 * for 10 s (AD-104) so the page that opens right after a loader does not ask again for what the loader just read; a
 * mutation's `invalidateQueries` ignores this, so the user's own actions still refresh at once.
 */
export const queryClient = new QueryClient({
  defaultOptions: { queries: { retry: false, staleTime: 10_000 } },
})
