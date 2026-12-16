"""清理页面里的 `glass-page` 覆写块（V7 视觉规范 A3/A4 禁止项）。

做法：
1. 从 `<style scoped>` 中删除选择器含 `.glass-page` 的规则；
2. 删除 `@keyframes glass-rise`（只为该覆写服务）；
3. `@media` 里若被删空则整块删除；
4. 模板里去掉 `glass-page` class（保留 `page` / `page-enter`）。

保留 `page-enter`：那是全局 `.page-enter` 入场动画，属于 V7 允许的动效。
"""
import re
import sys
from pathlib import Path


def split_rules(text: str):
    """把 CSS 文本按顶层块切开，返回 [(前导文本, 选择器/头, 块体或 None, 原始片段)]。"""
    out = []
    i = 0
    n = len(text)
    buf_start = 0
    while i < n:
        # 找下一个 '{' 或结尾
        brace = text.find('{', i)
        if brace < 0:
            out.append((text[buf_start:], None, None, ''))
            break
        head = text[buf_start:brace]
        # 匹配块体
        depth = 1
        j = brace + 1
        while j < n and depth > 0:
            if text[j] == '{':
                depth += 1
            elif text[j] == '}':
                depth -= 1
            j += 1
        body = text[brace + 1:j - 1]
        out.append((head, body, (head, body), text[buf_start:j]))
        # 前导评论归属下一个块
        buf_start = j
        i = j
    return out


def strip_glass(style_text: str) -> str:
    """删除含 .glass-page 的规则与 glass-rise 关键帧。"""
    result = []
    i = 0
    n = len(style_text)

    def match_block(start):
        """从 start（'{' 之前的位置）找到其块结束。返回 (head, body, end_index)。"""
        brace = style_text.find('{', start)
        if brace < 0:
            return None
        depth = 1
        j = brace + 1
        while j < n and depth > 0:
            if style_text[j] == '{':
                depth += 1
            elif style_text[j] == '}':
                depth -= 1
            j += 1
        return style_text[start:brace], style_text[brace + 1:j - 1], j

    while i < n:
        # 保留注释与空白，直到下一个 selector 起点
        next_comment = style_text.find('/*', i)
        next_brace = style_text.find('{', i)
        if next_brace < 0:
            result.append(style_text[i:])
            break
        if 0 <= next_comment < next_brace:
            comment_end = style_text.find('*/', next_comment)
            if comment_end < 0:
                result.append(style_text[i:])
                break
            result.append(style_text[i:comment_end + 2])
            i = comment_end + 2
            continue

        matched = match_block(i)
        if matched is None:
            result.append(style_text[i:])
            break
        head, body, end = matched
        selector = head.strip()

        if selector.startswith('@keyframes glass-rise'):
            i = end
            continue

        if selector.startswith('@media'):
            # 递归清理内部；若清空则整块丢弃
            inner = strip_glass(body)
            if inner.strip() == '':
                i = end
                continue
            result.append(head + '{' + inner + '}')
            i = end
            continue

        if '.glass-page' in head or 'glass-rise' in body:
            i = end
            continue

        result.append(style_text[i:end])
        i = end

    return ''.join(result)


def process(path: Path) -> bool:
    text = path.read_text(encoding='utf-8')
    if 'glass-page' not in text:
        return False
    original = text

    # 1) 模板/脚本里去掉 glass-page class
    text = re.sub(r'\bclass="([^"]*?)\bglass-page\b\s*([^"]*)"',
                  lambda m: 'class="' + (m.group(1) + ' ' + m.group(2)).replace('  ', ' ').strip() + '"',
                  text)
    text = text.replace("'glass-page ',", '').replace("'glass-page'", '')

    # 2) style 块清理
    def fix_style(m):
        return '<style scoped>' + strip_glass(m.group(1)) + '</style>'

    text = re.sub(r'<style scoped>(.*?)</style>', fix_style, text, flags=re.S)

    # 3) 清掉遗留的空 style 块
    text = re.sub(r'<style scoped>\s*</style>\s*', '', text)
    # 4) 压缩多余空行
    text = re.sub(r'\n{3,}', '\n\n', text)

    if text != original:
        path.write_text(text, encoding='utf-8')
        return True
    return False


def main():
    root = Path(sys.argv[1])
    changed = []
    for path in sorted(root.rglob('*.vue')):
        if process(path):
            changed.append(path.name)
    print(f'changed {len(changed)} files')
    for name in changed:
        print(' ', name)


if __name__ == '__main__':
    main()
