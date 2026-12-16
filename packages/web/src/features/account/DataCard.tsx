import { useMutation } from '@tanstack/react-query'
import { exportMyData } from '@/api/generated/clients/exportMyData'
import type { AccountExportResponse } from '@/api/generated/types/AccountExportResponse'
import { Button } from '@/components/ui/button'
import { boxClass, boxTitleClass } from '@/components/ui/styles'
import { notify } from '@/lib/notify'
import { exportCounts, exportFileName, exportRefusal } from './exportRules'
import { saveJsonFile } from './saveFile'

/** The card "Seus dados": downloads everything the forum holds about the user and counts it. */
export function DataCard() {
  const download = useMutation({
    mutationFn: () => exportMyData().unwrap(),
    onSuccess: (data) => saveJsonFile(exportFileName(new Date()), data),
    onError: (error) => notify.error(exportRefusal(error)),
  })

  return (
    <section className={boxClass}>
      <h2 className={boxTitleClass}>Seus dados</h2>
      <div className="flex flex-col gap-3 p-4">
        <p className="max-w-[75ch] text-sm">
          Baixe uma cópia do que o fórum guarda sobre você, em JSON: perfil, posts, comentários, votos,
          anexos, denúncias que você fez e notificações.
        </p>
        <Button className="dense:self-start" disabled={download.isPending} onClick={() => download.mutate()}>
          Baixar meus dados
        </Button>
        {download.data && <Summary data={download.data} />}
      </div>
    </section>
  )
}

function Summary({ data }: { data: AccountExportResponse }) {
  return (
    <div role="status" className="flex flex-col gap-2 rounded-md bg-muted px-4 py-3 text-sm">
      <span className="font-semibold">Exportação pronta</span>
      <dl className="flex flex-col gap-1.5">
        {exportCounts(data).map(([name, count]) => (
          <div key={name} className="flex justify-between tabular-nums">
            <dt>{name}</dt>
            <dd className="font-semibold">{count}</dd>
          </div>
        ))}
      </dl>
      <span className="text-[13px] text-muted-foreground">Os links dos anexos expiram em 5 minutos.</span>
    </div>
  )
}
