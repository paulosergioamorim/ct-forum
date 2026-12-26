#!/usr/bin/env python3
"""Print every comment block of the tracked sources, with the line of code that follows it.

Usage, from the repository root: list_comments.py [path ...]
Output: `=== file`, then `first-last| comment text  >> next line`. Trailing comments are not listed.
"""
import re
import subprocess
import sys

EXTS = ('.kt', '.kts', '.ts', '.tsx', '.js', '.mjs', '.cjs', '.css', '.java', '.yml', '.yaml',
        '.properties', '.toml', '.sh', '.ftl', '.conf', '.html', '.xml', 'Dockerfile')
HASH_EXTS = ('.yml', '.yaml', '.properties', '.toml', '.sh', '.conf', 'Dockerfile')
SKIPPED = ('.claude/', '.agents/', '.specs/')
PAIRS = (('/*', '*/'), ('{/*', '*/'), ('<!--', '-->'), ('<#--', '-->'))


def block_end(lines, start, hashy):
    """Index of the last line of the comment block that begins at `start`, or None."""
    text = lines[start].strip()
    prefix = '#' if hashy else '//'
    if text.startswith(prefix) and not text.startswith('#!'):
        end = start
        while end + 1 < len(lines) and lines[end + 1].strip().startswith(prefix):
            end += 1
        return end
    for opening, closing in () if hashy else PAIRS:
        if text.startswith(opening):
            end = start
            while end < len(lines) - 1 and closing not in lines[end]:
                end += 1
            return end
    return None


def clean(line):
    return re.sub(r'^\s*(/\*\*|/\*|\*/|\*|//|#)\s?', '', line).replace('*/', '').strip()


def main(paths):
    listed = subprocess.check_output(['git', 'ls-files', '--', *paths], text=True).splitlines()
    for path in listed:
        if not path.endswith(EXTS) or path.startswith(SKIPPED) or 'lock' in path:
            continue
        with open(path, encoding='utf-8') as source:
            lines = source.read().split('\n')
        hashy = path.endswith(HASH_EXTS)
        start, titled = 0, False
        while start < len(lines):
            end = block_end(lines, start, hashy)
            if end is None:
                start += 1
                continue
            if not titled:
                print('===', path)
                titled = True
            text = ' '.join(map(clean, lines[start:end + 1])).strip()
            following = lines[end + 1].strip()[:80] if end + 1 < len(lines) else ''
            print(f'{start + 1}-{end + 1}| {text}  >> {following}')
            start = end + 1


if __name__ == '__main__':
    main(sys.argv[1:])
