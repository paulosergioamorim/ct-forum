import type { ComponentProps } from 'react'
import ReactMarkdown, { type Components } from 'react-markdown'
import remarkGfm from 'remark-gfm'
import { isAllowedLink } from '@/lib/markdownLinks'

function ExternalLink({ href, children }: ComponentProps<'a'>) {
  if (!isAllowedLink(href)) return <span>{children}</span>
  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer nofollow ugc"
      className="text-accent underline underline-offset-2"
    >
      {children}
    </a>
  )
}

// An image is never loaded (AD-039): its alt text links to the address, like any other link.
function ImageAsLink({ src, alt }: ComponentProps<'img'>) {
  const text = alt || src || ''
  return <ExternalLink href={typeof src === 'string' ? src : undefined}>{text}</ExternalLink>
}

const components: Components = {
  a: ExternalLink,
  img: ImageAsLink,
  h1: (p) => <h2 className="mt-4 mb-2 text-xl font-semibold" {...strip(p)} />,
  h2: (p) => <h3 className="mt-4 mb-2 text-lg font-semibold" {...strip(p)} />,
  h3: (p) => <h4 className="mt-3 mb-1 font-semibold" {...strip(p)} />,
  p: (p) => <p className="my-2 leading-relaxed" {...strip(p)} />,
  ul: (p) => <ul className="my-2 list-disc pl-6" {...strip(p)} />,
  ol: (p) => <ol className="my-2 list-decimal pl-6" {...strip(p)} />,
  blockquote: (p) => (
    <blockquote className="my-2 border-l-3 border-border pl-4 text-muted-foreground" {...strip(p)} />
  ),
  pre: (p) => (
    <pre
      className="my-2 max-w-full overflow-x-auto rounded-md bg-muted p-4 font-mono text-[13px] [&_code]:bg-transparent [&_code]:p-0 [&_code]:text-[1em]"
      {...strip(p)}
    />
  ),
  code: (p) => <code className="rounded-md bg-muted px-1.5 py-0.5 font-mono text-[0.85em]" {...strip(p)} />,
  table: ({ children }) => (
    <div className="my-2 max-w-full overflow-x-auto">
      <table className="border-collapse text-sm">{children}</table>
    </div>
  ),
  th: (p) => (
    <th className="border border-border bg-muted px-3 py-1.5 text-left font-semibold" {...strip(p)} />
  ),
  td: (p) => <td className="border border-border px-3 py-1.5" {...strip(p)} />,
}

/** Drops the `node` prop react-markdown passes, which is not a DOM attribute. */
function strip<T extends { node?: unknown }>({ node: _node, ...rest }: T) {
  return rest
}

/** A post or comment body: CommonMark with GFM, no HTML, no image, links only to http, https and mailto. */
export function Markdown({ children }: { children: string }) {
  return (
    <div className="min-w-0 break-words">
      <ReactMarkdown remarkPlugins={[remarkGfm]} components={components} urlTransform={(url) => url}>
        {children}
      </ReactMarkdown>
    </div>
  )
}
