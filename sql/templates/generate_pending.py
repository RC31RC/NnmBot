"""将图片模板写成待手工执行的编号增量。"""

import argparse
from pathlib import Path
import re

from apple.generate import document as apple_document
from material.generate import document as material_document
from orokin.generate import document as orokin_document
from worldstate.generate import document as worldstate_document
from apple.generate import statements as apple_statements
from material.generate import SCENES, statements as material_statements
from orokin.generate import statements as orokin_statements
from worldstate.generate import statements as worldstate_statements

SQL_DIRECTORY = Path(__file__).resolve().parents[1]
INCREMENT_NAME = re.compile(r"(?:0[1-9]|[1-9][0-9])_[a-z0-9_]+\.sql")
OPTIONAL_THEMES = {"apple": ("Apple 风格", apple_statements),
                   "worldstate": ("世界状态风格", worldstate_statements),
                   "orokin": ("奥罗金晶庭", orokin_statements)}


def previous_documents(output, layout='md3'):
    """按执行顺序读取目标编号之前的内置模板，用于识别自定义 HTML。"""
    documents = {}
    delimiter = re.escape(f'${layout}$')
    template_row = re.compile(r"\('([^']+)', '([^']+)', '(?:[^']|'')*', " + delimiter
                              + r"\n(.*?)\n" + delimiter + r"\)", re.S)
    installed_row = re.compile(r"SELECT theme\.id, '" + re.escape(layout)
                               + r"-([^']+)', '(?:[^']|'')*', command\.id, '([^']+)',\n"
                               + delimiter + r"\n(.*?)\n" + delimiter + r", true", re.S)
    paths = [SQL_DIRECTORY / "init.sql", *sorted(
        path for path in SQL_DIRECTORY.iterdir()
        if INCREMENT_NAME.fullmatch(path.name) and path.name < output.name
    )]
    for path in paths:
        content = path.read_text(encoding="utf-8")
        documents.update({(code, scene): document for code, scene, document in
                          template_row.findall(content)})
        for template_code, scene, document in installed_row.findall(content):
            documents[(template_code.removesuffix(f'-{scene}'), scene)] = document
    return documents


def add_scenes(codes, target, anchor):
    """按同一命令已有的模板定位各内置主题，补装缺失的场景。"""
    statements = []
    for layout, document in [('md3', material_document), ('apple', apple_document),
                             ('worldstate', worldstate_document), ('orokin', orokin_document)]:
        rows = []
        for code in sorted(codes):
            scene = SCENES[code, target]
            title = scene.title.replace("'", "''")
            html = document(scene)
            assert f'${layout}$' not in html
            rows.append(f"    ('{code}', '{target}', '{title}', ${layout}$\n{html}\n${layout}$)")
        seed = ',\n'.join(rows)
        statements.append(f"""-- 按已有模板安装同一命令的另一场景，已分配的自定义模板优先。
WITH seed (command_code, scene, name, html) AS (
    VALUES
{seed}
)
INSERT INTO nnmbot.bot_command_template (theme_id, template_code, name, command_id, scene, html_content, enabled)
SELECT feature.theme_id, '{layout}-' || seed.command_code || '-' || seed.scene,
    seed.name, command.id, seed.scene, seed.html, true
FROM seed
JOIN nnmbot.bot_command command ON command.code = seed.command_code
JOIN nnmbot.bot_command_template feature ON feature.command_id = command.id AND feature.scene = '{anchor}'
    AND feature.template_code = '{layout}-' || seed.command_code || '-{anchor}'
WHERE NOT EXISTS (
    SELECT 1 FROM nnmbot.bot_command_template existing
    WHERE existing.theme_id = feature.theme_id AND existing.command_id = command.id AND existing.scene = seed.scene
)
ON CONFLICT DO NOTHING;""")
    return "\n\n".join(statements)


def main():
    """验证输出路径及命令场景后，写入指定增量。"""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, required=True, help="sql/ 根目录的编号 SQL 文件")
    parser.add_argument("--theme", choices=("material", *OPTIONAL_THEMES, "all"), default="material",
                        help="模板主题，默认为 material")
    parser.add_argument("--scene", action="append", help="命令编码:场景，可重复指定")
    parser.add_argument("--refresh-defaults", action="store_true", help="仅更新与旧版本相符的内置模板")
    parser.add_argument("--add-primary", action="append", default=[], help="为已有用法的命令补装四主题主场景，可重复指定")
    parser.add_argument("--add-usage", action="append", default=[], help="为已有主场景的命令补装四主题用法，可重复指定")
    args = parser.parse_args()
    for code in args.add_primary + args.add_usage:
        if args.theme != 'all' or (code, 'usage') not in SCENES or (code, 'primary') not in SCENES:
            parser.error("补装场景需要 --theme all 和同时定义了用法与主场景的命令")

    output = args.output.resolve()
    if output.parent != SQL_DIRECTORY or INCREMENT_NAME.fullmatch(output.name) is None:
        parser.error("--output 必须是 sql/ 根目录中的编号增量，例如 01_riven_analysis_template.sql")
    if args.theme == "all":
        if not args.refresh_defaults:
            parser.error("--theme all 需要 --refresh-defaults")
        scenes = {tuple(scene.split(":", 1)) for scene in args.scene} if args.scene else set(SCENES)
        unknown = scenes - SCENES.keys()
        if unknown:
            parser.error("未定义的模板场景 " + "、".join(":".join(scene) for scene in sorted(unknown)))
        updates = []
        for layout, generator in [("md3", material_statements),
                                  *((key, generator) for key, (_, generator) in OPTIONAL_THEMES.items())]:
            previous = previous_documents(output, layout)
            available = scenes & previous.keys()
            # 各主题独立比较，允许单次只调整其中几个主题。
            document = {'md3': material_document, 'apple': apple_document,
                        'worldstate': worldstate_document, 'orokin': orokin_document}[layout]
            available = {key for key in available if document(SCENES[key]) != previous[key]}
            if available:
                updates.append(generator(available, previous).strip())
        if args.add_primary:
            updates.append(add_scenes(set(args.add_primary), 'primary', 'usage'))
        if args.add_usage:
            updates.append(add_scenes(set(args.add_usage), 'usage', 'primary'))
        if not updates:
            parser.error("在目标编号之前找不到选定的模板场景")
        sql = "\n\n".join(updates)
        summary = "更新各主题的选定内置模板，开发者手工执行。"
    elif args.theme in OPTIONAL_THEMES:
        if args.scene:
            parser.error(f"--theme {args.theme} 按执行顺序确定可用场景，无需指定场景")
        theme_name, theme_statements = OPTIONAL_THEMES[args.theme]
        previous = previous_documents(output, args.theme) if args.refresh_defaults else None
        # 新命令由其后的增量注册并安装场景。本次只引用此前已发布或已安装的场景。
        scenes = SCENES.keys() & (previous if previous is not None else previous_documents(output)).keys()
        if not scenes:
            parser.error("在目标编号之前找不到可用的模板场景")
        try:
            sql = theme_statements(scenes, previous).strip()
        except ValueError as no_changes:
            parser.error(str(no_changes))
        summary = (f"更新 {theme_name}命令图片模板，开发者手工执行。" if args.refresh_defaults
                   else f"{theme_name}命令图片主题，开发者手工执行。")
    else:
        if not args.scene and not args.refresh_defaults:
            parser.error("使用 --scene 指定要安装的场景")
        scenes = {tuple(scene.split(":", 1)) for scene in args.scene} if args.scene else set(SCENES)
        unknown = scenes - SCENES.keys()
        if unknown:
            parser.error("未定义的模板场景 " + "、".join(":".join(scene) for scene in sorted(unknown)))

        previous = previous_documents(output) if args.refresh_defaults else None
        if previous is not None and (missing := scenes - previous.keys()):
            parser.error("找不到旧版本的模板场景 " + "、".join(":".join(scene) for scene in sorted(missing)))
        sql = material_statements(scenes, previous).strip()
        summary = "默认主题的选定场景，开发者手工执行。"

    try:
        with output.open("x", encoding="utf-8") as pending:
            pending.write(f"-- {summary}\n\nBEGIN;\n\n{sql}\n\nCOMMIT;\n")
    except FileExistsError:
        parser.error(f"编号脚本已存在：{output.name}")


if __name__ == "__main__":
    main()
