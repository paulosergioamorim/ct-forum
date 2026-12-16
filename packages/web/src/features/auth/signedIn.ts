import { userManager } from './oidc'

/** Whether a user is stored: false while the code of a login is still being exchanged, and for a visitor. */
export async function signedIn() {
  return (await userManager.getUser()) !== null
}
