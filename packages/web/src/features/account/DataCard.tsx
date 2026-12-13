import { useMutation } from '@tanstack/react-query'
import { exportMyData } from '@/api/generated/clients/exportMyData'
import type { AccountExportResponse } from '@/api/generated/types/AccountExportResponse'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/cn'
import { notify } from '@/lib/notify'
import { cardClass, titleClass } from './cardClasses'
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
    <section className={cardClass}>
      <h2 className={cn(titleClass, 'bg-cat-5')}>Seus dados</h2>
      <div className="flex flex-col gap-3 p-3.5">
        <p className="text-[15px] leading-[1.45] font-medium">
          Baixe uma cópia do que o fórum guarda sobre você, em JSON: perfil, posts, comentários, votos,
          anexos, denúncias que você fez e notificações.
        </p>
        <Button className="h-13" disabled={download.isPending} onClick={() => download.mutate()}>
          Baixar meus dados
        </Button>
        {download.data && <Summary data={download.data} />}
      </div>
    </section>
  )
}

function Summary({ data }: { data: AccountExportResponse }) {
  return (
    <div role="status" className="flex flex-col gap-1.5 border border-border bg-background px-3 py-2.5">
      <span className="font-mono text-[13px] font-bold">Exportação pronta</span>
      <dl className="flex flex-col gap-1.5">
        {exportCounts(data).map(([name, count]) => (
          <div key={name} className="flex justify-between font-mono text-[13px]">
            <dt>{name}</dt>
            <dd className="font-semibold">{count}</dd>
          </div>
        ))}
      </dl>
      <span className="font-mono text-xs text-muted-foreground">
        Os links dos anexos expiram em 5 minutos.
      </span>
    </div>
  )
}
