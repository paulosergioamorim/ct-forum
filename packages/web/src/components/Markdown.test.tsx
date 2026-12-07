import { render, screen } from '@testing-library/react'
import { expect, test } from 'vitest'
import { isAllowedLink } from '../lib/markdownLinks'
import { Markdown } from './Markdown'

function html(source: string) {
  return render(<Markdown>{source}</Markdown>).container
}

test('HTML outside code is shown as text, never as an element', () => {
  const c = html('antes <script>x</script> depois\n\n<b>negrito</b>')
  expect(c.querySelector('script')).toBeNull()
  expect(c.querySelector('b')).toBeNull()
  expect(c.textContent).toContain('<script>x</script>')
})

test('CommonMark and the GFM tables and strikethrough render', () => {
  const c = html('# Título\n\n**forte** e ~~riscado~~\n\n| a | b |\n|---|---|\n| 1 | 2 |')
  expect(c.querySelector('strong')?.textContent).toBe('forte')
  expect(c.querySelector('del')?.textContent).toBe('riscado')
  expect(c.querySelectorAll('td')).toHaveLength(2)
})

test('an image written as Markdown is its alt text linking to the address, with no <img>', () => {
  const c = html('![gato](https://exemplo.com/gato.png)')
  expect(c.querySelector('img')).toBeNull()
  const link = screen.getByRole('link', { name: 'gato' })
  expect(link.getAttribute('href')).toBe('https://exemplo.com/gato.png')
})

test('an image with a javascript address is plain text', () => {
  const c = html('![x](javascript:alert(1))')
  expect(c.querySelector('img')).toBeNull()
  expect(c.querySelector('a')).toBeNull()
})

test('links: http, https and mailto are links; javascript, data, ftp and relative are plain', () => {
  const c = html(
    [
      '[a](javascript:alert(1))',
      '[b](https://exemplo.com)',
      '[c](mailto:a@uni.edu.br)',
      '[d](http://exemplo.com)',
      '[e](data:text/html;base64,AAAA)',
      '[f](/interno)',
      '[g](ftp://exemplo.com/arquivo)',
      'ftp://exemplo.com/arquivo',
    ].join('\n\n'),
  )
  const hrefs = [...c.querySelectorAll('a')].map((a) => a.getAttribute('href'))
  expect(hrefs).toEqual(['https://exemplo.com', 'mailto:a@uni.edu.br', 'http://exemplo.com'])
  expect(c.textContent).toContain('a')
  expect(c.textContent).toContain('ftp://exemplo.com/arquivo')
})

test('a bare address is an automatic link', () => {
  const c = html('veja https://exemplo.com/x agora')
  expect(c.querySelector('a')?.getAttribute('href')).toBe('https://exemplo.com/x')
})

test('every external link opens in a new tab with noopener noreferrer nofollow ugc and has no preview', () => {
  const c = html('[b](https://exemplo.com)')
  const a = c.querySelector('a')
  expect(a?.getAttribute('target')).toBe('_blank')
  expect(a?.getAttribute('rel')).toBe('noopener noreferrer nofollow ugc')
  expect(c.querySelector('img, iframe, video, audio, embed, object')).toBeNull()
})

test('a table sits inside a box that scrolls sideways', () => {
  const rows = Array.from({ length: 100 }, (_, i) => `| ${i} | x |`).join('\n')
  const c = html(`| n | v |\n|---|---|\n${rows}`)
  const table = c.querySelector('table')
  expect(table?.parentElement?.className).toContain('overflow-x-auto')
  expect(c.querySelectorAll('tbody tr')).toHaveLength(100)
})

test('isAllowedLink refuses what is not an absolute http, https or mailto address', () => {
  expect(isAllowedLink(undefined)).toBe(false)
  expect(isAllowedLink('')).toBe(false)
  expect(isAllowedLink('HTTPS://EXEMPLO.COM')).toBe(true)
  expect(isAllowedLink('//exemplo.com')).toBe(false)
  expect(isAllowedLink('vbscript:x')).toBe(false)
})
