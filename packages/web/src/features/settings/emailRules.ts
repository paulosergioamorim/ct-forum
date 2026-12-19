import type { EmailPreferencesResponse } from '@/api/generated/types/EmailPreferencesResponse'
import type { EmailTypeResponseTypeEnumKey } from '@/api/generated/types/EmailTypeResponse'

export type EmailType = EmailTypeResponseTypeEnumKey

export const GLOBAL_LABEL = 'Receber emails'
export const SAVED_MESSAGE = 'Preferência salva'
export const SAVE_FAILED_MESSAGE = 'Não foi possível salvar. Tente de novo.'
export const GLOBAL_OFF_NOTE = 'Nenhum email será enviado enquanto "Receber emails" estiver desligado.'

const TYPE_LABELS: Record<EmailType, string> = {
  REPLY: 'Respostas',
  MENTION: 'Menções',
  MODERATION: 'Avisos de moderação',
}

export const typeLabel = (type: EmailType) => TYPE_LABELS[type]

/** The preferences with the global switch set; every type switch stays as it was. */
export function withGlobal(
  preferences: EmailPreferencesResponse,
  enabled: boolean,
): EmailPreferencesResponse {
  return { ...preferences, enabled }
}

/** The preferences with one type switch set; the global switch and the other types stay as they were. */
export function withType(
  preferences: EmailPreferencesResponse,
  type: EmailType,
  enabled: boolean,
): EmailPreferencesResponse {
  return {
    ...preferences,
    types: preferences.types.map((item) => (item.type === type ? { ...item, enabled } : item)),
  }
}

export function typeEnabled(preferences: EmailPreferencesResponse, type: EmailType): boolean {
  return preferences.types.find((item) => item.type === type)?.enabled ?? true
}
