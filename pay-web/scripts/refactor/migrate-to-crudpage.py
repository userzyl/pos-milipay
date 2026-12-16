"""把列表页的裸 `<section class="page page-enter">` 骨架改为 `CrudPage` 套件。

只做**结构等价迁移**，不动任何业务逻辑：
  1. `<section class="page ...">` → `<CrudPage title description>`
  2. `<header class="page__header"><div><h1 class=page__title>…</h1><p class=page__hint>…</p></div>
     [<div class=page__actions>…</div> | 直接动作按钮]</header>` → `#actions` 插槽 + 页头参数
  3. `<PayStatStrip …/>` → `#overview` 插槽
  4. 收尾 `</section>` → `</CrudPage>`

识别不到的一律跳过并打印文件名，由人工处理（宁可少改，不要改错）。
"""
import re
import sys
from pathlib import Path

CRUD_IMPORT_HINT = 'CrudPage'

TITLE_RE = re.compile(r'<h1 class="page__title"[^>]*>(.*?)</h1>', re.S)
HINT_RE = re.compile(r'<p class="page__hint"[^>]*>(.*?)</p>', re.S)
HEADER_RE = re.compile(
    r'<header class="page__header">(?P<body>.*?)</header>', re.S
)
STAT_RE = re.compile(r'<PayStatStrip\b(?P<attrs>[^>]*?)/>', re.S)


def strip_tags(text: str) -> str:
    return re.sub(r'<[^>]+>', '', text).strip()


def clean_desc(text: str) -> str:
    """把多行说明压成单行（CrudPage 的 description 是一句话）。"""
    flat = re.sub(r'\s+', ' ', strip_tags(text)).strip()
    return flat


def extract_actions(body: str) -> tuple[str, str]:
    """从 header body 里剥出动作区，返回 (剩余标题区, 动作 HTML)。"""
    # 形如 <div class="page__actions">…</div>
    m = re.search(r'<div class="page__actions">(?P<inner>.*?)</div>\s*$', body, re.S)
    if m:
        return body[: m.start()], m.group('inner').strip()

    # 形如 <ExportButton …/> 或 <button …>…</button> 直接跟在标题块后
    tail = re.search(
        r'(?P<actions>(?:<(?:ExportButton|button|a)\b.*?</(?:button|a)>|<ExportButton\b[^>]*/>)\s*)$',
        body,
        re.S,
    )
    if tail and '<h1' not in tail.group('actions'):
        return body[: tail.start()], tail.group('actions').strip()

    # 单个自闭合导出按钮（属性里有 />）
    tail2 = re.search(r'(?P<actions><ExportButton\b[\s\S]*?/>)\s*$', body, re.S)
    if tail2:
        return body[: tail2.start()], tail2.group('actions').strip()

    return body, ''


def migrate(path: Path) -> bool:
    text = path.read_text(encoding='utf-8')
    if 'CrudPage' in text:
        return False
    open_tag = re.search(r'<section class="page[^"]*">', text)
    if not open_tag:
        return False
    header = HEADER_RE.search(text, open_tag.end())
    if not header:
        return False

    title_m = TITLE_RE.search(header.group('body'))
    if not title_m:
        return False
    title = clean_desc(title_m.group(1))
    hint_m = HINT_RE.search(header.group('body'))
    description = clean_desc(hint_m.group(1)) if hint_m else ''

    body_without_actions, actions = extract_actions(header.group('body'))
    # 标题区若在剥动作后还残留非空元素，说明结构不标准 → 跳过
    residual = re.sub(r'<h1 class="page__title"[^>]*>.*?</h1>', '', body_without_actions, flags=re.S)
    residual = re.sub(r'<p class="page__hint"[^>]*>.*?</p>', '', residual, flags=re.S)
    residual = residual.replace('<div>', '').replace('</div>', '').strip()
    if residual:
        return False

    # 组装新页头
    new_head = [f'<CrudPage', f'    title="{title}"']
    if description:
        new_head.append(f'    description="{description}"')
    new_head[-1] += '>'
    head_block = '\n  '.join(new_head)
    if actions:
        head_block += f'\n    <template #actions>\n{indent(actions, 6)}\n    </template>'

    # 替换 section 开标签 + header 整块
    text = text[: open_tag.start()] + head_block + text[header.end():]

    # PayStatStrip → overview 插槽
    stat = STAT_RE.search(text)
    if stat:
        attrs = stat.group('attrs').strip()
        replacement = f'<template #overview>\n      <PayStatStrip {attrs} />\n    </template>'
        text = text[: stat.start()] + replacement + text[stat.end():]

    # 结尾 section → CrudPage
    idx = text.rfind('</section>')
    if idx < 0:
        return False
    text = text[:idx] + '</CrudPage>' + text[idx + len('</section>'):]

    path.write_text(text, encoding='utf-8')
    return True


def indent(html: str, spaces: int) -> str:
    pad = ' ' * spaces
    return '\n'.join(pad + line if line.strip() else line for line in html.splitlines())


def main() -> None:
    root = Path(sys.argv[1])
    done, skipped = [], []
    for path in sorted(root.rglob('*.vue')):
        if path.name.endswith('.test.vue'):
            continue
        try:
            if migrate(path):
                done.append(str(path.relative_to(root)))
            else:
                skipped.append(str(path.relative_to(root)))
        except Exception as exc:  # noqa: BLE001
            skipped.append(f'{path.relative_to(root)}  ({exc})')
    print(f'migrated {len(done)}:')
    for item in done:
        print('  +', item)
    print(f'skipped {len(skipped)}')


if __name__ == '__main__':
    main()
