import { motion } from 'motion/react'
import { useId } from 'react'
import type { EmailPreferencesResponse } from '@/api/generated/types/EmailPreferencesResponse'
import { QueryState } from '@/components/ui/QueryState'
import { boxClass, boxTitleClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { FADE } from '@/lib/motion'
import { useEmailPreferences, useGlobalEmailSwitch, useTypeEmailSwitch } from './emailPreferences'
import { type EmailType, GLOBAL_LABEL, GLOBAL_OFF_NOTE, typeEnabled, typeLabel } from './emailRules'

type SwitchProps = { label: string; checked: boolean; pending: boolean; onChange: (enabled: boolean) => void }

function Switch({ label, checked, pending, onChange }: SwitchProps) {
  const labelId = useId()
  return (
    <div className="flex items-center justify-between gap-4 px-4 py-3">
      <span id={labelId} className="text-sm">
        {label}
      </span>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-labelledby={labelId}
        disabled={pending}
        onClick={() => onChange(!checked)}
        className={cn(
          'flex h-6 w-11 flex-none cursor-pointer items-center rounded-full border border-border p-0.5 disabled:cursor-wait disabled:opacity-60',
          checked ? 'bg-primary' : 'bg-muted',
        )}
      >
        <motion.span
          animate={{ x: checked ? 20 : 0 }}
          transition={FADE}
          className="size-4.5 rounded-full border border-border bg-card"
        />
      </button>
    </div>
  )
}

function TypeSwitch({
  type,
  preferences,
  dimmed,
}: {
  type: EmailType
  preferences: EmailPreferencesResponse
  dimmed: boolean
}) {
  const { pending, set } = useTypeEmailSwitch(type)
  return (
    <li className={cn(dimmed && 'opacity-60')}>
      <Switch
        label={typeLabel(type)}
        checked={typeEnabled(preferences, type)}
        pending={pending}
        onChange={set}
      />
    </li>
  )
}

function Switches({ preferences }: { preferences: EmailPreferencesResponse }) {
  const global = useGlobalEmailSwitch()
  return (
    <div className="divide-y divide-border">
      <Switch
        label={GLOBAL_LABEL}
        checked={preferences.enabled}
        pending={global.pending}
        onChange={global.set}
      />
      {!preferences.enabled && (
        <p className="px-4 py-3 text-[13px] text-muted-foreground">{GLOBAL_OFF_NOTE}</p>
      )}
      <ul className="divide-y divide-border">
        {preferences.types.map(({ type }) => (
          <TypeSwitch key={type} type={type} preferences={preferences} dimmed={!preferences.enabled} />
        ))}
      </ul>
    </div>
  )
}

/** The Email box of Configurações: the global switch and one switch per type of email. */
export function EmailSection() {
  const query = useEmailPreferences()
  const titleId = useId()
  return (
    <section aria-labelledby={titleId} className={cn(boxClass, 'flex flex-col')}>
      <h2 id={titleId} className={boxTitleClass}>
        Email
      </h2>
      <QueryState query={query}>{(preferences) => <Switches preferences={preferences} />}</QueryState>
    </section>
  )
}
