#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Markdown → DOCX 转换器（课程交付用）
=====================================
把 docs/*.md 汇总成一份可提交的 .docx：标题层级、表格、代码块、列表、加粗/行内代码都保留。

为什么自己写：pip 装不来第三方转换库（本机网络受限），而 python-docx 已随附。
限制（够课程用）：不解析图片、脚注、HTML 内嵌、复杂嵌套列表。

用法：
    python tools/md_to_docx.py --out docs/ArenaOps-项目说明文档.docx \
        --title "ArenaOps 游戏运营与对局治理平台" --subtitle "项目说明文档" \
        docs/01-选题论证.md docs/02-需求规格.md ...
"""

import argparse
import os
import re
import sys

from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor

CN_FONT = "微软雅黑"
MONO_FONT = "Consolas"

# ---------------------------------------------------------------- 字体工具


def set_run_font(run, name=CN_FONT, size=None, bold=None, color=None, mono=False):
    font_name = MONO_FONT if mono else name
    run.font.name = font_name
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.find(qn("w:rFonts"))
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    rfonts.set(qn("w:ascii"), font_name)
    rfonts.set(qn("w:hAnsi"), font_name)
    rfonts.set(qn("w:eastAsia"), font_name)
    if size is not None:
        run.font.size = Pt(size)
    if bold is not None:
        run.font.bold = bold
    if color is not None:
        run.font.color.rgb = color


def shade_paragraph(paragraph, hex_fill="F4F5F7"):
    pr = paragraph._p.get_or_add_pPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), hex_fill)
    pr.append(shd)


def shade_cell(cell, hex_fill="EDF1F7"):
    tcpr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), hex_fill)
    tcpr.append(shd)


# ---------------------------------------------------------------- 行内解析

INLINE_RE = re.compile(r"(\*\*.+?\*\*|`[^`]+`|\[[^\]]+\]\([^)]+\))")


def add_inline(paragraph, text, size=None, bold_all=False):
    """处理 **粗体**、`行内代码`、[文字](链接)"""
    for part in INLINE_RE.split(text):
        if not part:
            continue
        if part.startswith("**") and part.endswith("**") and len(part) > 4:
            run = paragraph.add_run(part[2:-2])
            set_run_font(run, size=size, bold=True)
        elif part.startswith("`") and part.endswith("`") and len(part) > 2:
            run = paragraph.add_run(part[1:-1])
            set_run_font(run, size=(size or 10.5) - 0.5, mono=True,
                         color=RGBColor(0xB0, 0x30, 0x60))
        elif part.startswith("[") and "](" in part:
            m = re.match(r"\[([^\]]+)\]\(([^)]+)\)", part)
            label = m.group(1)
            run = paragraph.add_run(label)
            set_run_font(run, size=size, color=RGBColor(0x1F, 0x4E, 0x9A))
        else:
            run = paragraph.add_run(part)
            set_run_font(run, size=size, bold=True if bold_all else None)


# ---------------------------------------------------------------- 表格

def split_row(line):
    line = line.strip()
    if line.startswith("|"):
        line = line[1:]
    if line.endswith("|"):
        line = line[:-1]
    # 处理 \| 转义
    cells = re.split(r"(?<!\\)\|", line)
    return [c.strip().replace("\\|", "|") for c in cells]


def is_separator_row(line):
    s = line.strip()
    if not s.startswith("|"):
        return False
    s = s.strip("|").replace(" ", "")
    return bool(s) and set(s) <= set("-:|")


def add_table(doc, rows):
    if not rows:
        return
    ncol = max(len(r) for r in rows)
    table = doc.add_table(rows=0, cols=ncol)
    table.style = "Table Grid"
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.autofit = True
    for ri, row in enumerate(rows):
        cells = table.add_row().cells
        for ci in range(ncol):
            text = row[ci] if ci < len(row) else ""
            cell = cells[ci]
            para = cell.paragraphs[0]
            para.paragraph_format.space_before = Pt(1)
            para.paragraph_format.space_after = Pt(1)
            if ri == 0:
                add_inline(para, text, size=9, bold_all=True)
                shade_cell(cell)
            else:
                add_inline(para, text, size=9)
    # 表格后空一行，避免和正文粘连
    doc.add_paragraph()


# ---------------------------------------------------------------- 主转换

def convert(md_path, doc, first_h1_as_title=True):
    with open(md_path, encoding="utf-8") as f:
        lines = f.read().splitlines()

    i = 0
    n = len(lines)
    in_code = False
    code_buf = []
    table_buf = []
    first_heading_seen = False

    def flush_table():
        nonlocal table_buf
        if table_buf:
            add_table(doc, table_buf)
            table_buf = []

    while i < n:
        raw = lines[i]
        line = raw.rstrip()

        # 代码块
        if line.strip().startswith("```"):
            if in_code:
                para = doc.add_paragraph()
                para.paragraph_format.space_before = Pt(2)
                para.paragraph_format.space_after = Pt(6)
                para.paragraph_format.left_indent = Cm(0.3)
                shade_paragraph(para)
                run = para.add_run("\n".join(code_buf))
                set_run_font(run, size=8.5, mono=True)
                code_buf = []
                in_code = False
            else:
                flush_table()
                in_code = True
            i += 1
            continue

        if in_code:
            code_buf.append(raw)
            i += 1
            continue

        # 表格
        if line.strip().startswith("|"):
            if is_separator_row(line):
                i += 1
                continue
            table_buf.append(split_row(line))
            i += 1
            continue
        else:
            flush_table()

        stripped = line.strip()

        # 空行
        if not stripped:
            i += 1
            continue

        # 分隔线
        if re.fullmatch(r"-{3,}|\*{3,}|_{3,}", stripped):
            i += 1
            continue

        # 标题
        m = re.match(r"^(#{1,4})\s+(.*)$", stripped)
        if m:
            level = len(m.group(1))
            text = m.group(2).strip()
            if level == 1 and first_h1_as_title and not first_heading_seen:
                first_heading_seen = True
                h = doc.add_heading(level=1)
                add_inline(h, text, size=17, bold_all=True)
            else:
                h = doc.add_heading(level=min(level, 4))
                add_inline(h, text, size={1: 16, 2: 13.5, 3: 12, 4: 11}.get(level, 11), bold_all=True)
            i += 1
            continue

        # 引用
        if stripped.startswith(">"):
            para = doc.add_paragraph()
            para.paragraph_format.left_indent = Cm(0.5)
            add_inline(para, stripped.lstrip("> ").strip(), size=9.5)
            for run in para.runs:
                run.font.italic = True
            shade_paragraph(para, "FBF7E8")
            i += 1
            continue

        # 无序列表
        m = re.match(r"^[-*+]\s+(.*)$", stripped)
        if m:
            para = doc.add_paragraph(style="List Bullet")
            para.paragraph_format.space_before = Pt(0)
            para.paragraph_format.space_after = Pt(0)
            add_inline(para, m.group(1), size=10.5)
            i += 1
            continue

        # 有序列表
        m = re.match(r"^\d+[.)]\s+(.*)$", stripped)
        if m:
            para = doc.add_paragraph(style="List Number")
            para.paragraph_format.space_before = Pt(0)
            para.paragraph_format.space_after = Pt(0)
            add_inline(para, m.group(1), size=10.5)
            i += 1
            continue

        # 普通段落
        para = doc.add_paragraph()
        para.paragraph_format.space_after = Pt(4)
        para.paragraph_format.line_spacing = 1.25
        add_inline(para, stripped, size=10.5)
        i += 1

    flush_table()


def add_cover(doc, title, subtitle, meta_lines):
    for _ in range(4):
        doc.add_paragraph()
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = p.add_run(title)
    set_run_font(run, size=26, bold=True, color=RGBColor(0x1F, 0x3A, 0x5F))

    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = p.add_run(subtitle)
    set_run_font(run, size=15, color=RGBColor(0x44, 0x55, 0x66))

    for _ in range(4):
        doc.add_paragraph()
    for line in meta_lines:
        p = doc.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        run = p.add_run(line)
        set_run_font(run, size=11, color=RGBColor(0x33, 0x33, 0x33))
    doc.add_page_break()


def setup_styles(doc):
    normal = doc.styles["Normal"]
    normal.font.name = CN_FONT
    normal.font.size = Pt(10.5)
    normal.element.rPr.rFonts.set(qn("w:eastAsia"), CN_FONT)
    for name in ("Heading 1", "Heading 2", "Heading 3", "Heading 4"):
        st = doc.styles[name]
        st.font.name = CN_FONT
        st.font.color.rgb = RGBColor(0x1F, 0x3A, 0x5F)
        if st.element.rPr is not None and st.element.rPr.rFonts is not None:
            st.element.rPr.rFonts.set(qn("w:eastAsia"), CN_FONT)
    section = doc.sections[0]
    section.page_width = Cm(21)
    section.page_height = Cm(29.7)
    section.top_margin = Cm(2.2)
    section.bottom_margin = Cm(2.2)
    section.left_margin = Cm(2.4)
    section.right_margin = Cm(2.4)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("inputs", nargs="+")
    ap.add_argument("--out", required=True)
    ap.add_argument("--title", default="ArenaOps")
    ap.add_argument("--subtitle", default="项目说明文档")
    ap.add_argument("--meta", action="append", default=[])
    ap.add_argument("--merge-title", action="store_true",
                    help="把每份 md 的文件名作为章标题插入")
    args = ap.parse_args()

    doc = Document()
    setup_styles(doc)
    add_cover(doc, args.title, args.subtitle,
              args.meta or ["2026 软件开发实践 · 期末项目", "Java Web 管理系统"])

    for idx, path in enumerate(args.inputs):
        if not os.path.exists(path):
            print("跳过（不存在）：%s" % path)
            continue
        if idx > 0:
            doc.add_page_break()
        convert(path, doc)

    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    doc.save(args.out)

    # 统计（便于核对有没有漏内容）
    n_par = len(doc.paragraphs)
    n_tbl = len(doc.tables)
    size = os.path.getsize(args.out)
    print("已生成：%s" % args.out)
    print("  段落 %d / 表格 %d / %.1f KB" % (n_par, n_tbl, size / 1024))


if __name__ == "__main__":
    sys.exit(main())
