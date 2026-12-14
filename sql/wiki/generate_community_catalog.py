#!/usr/bin/env python3
"""将已核对的灰机页名目录转为需手工执行的社区 SQL 增量。"""

import argparse
import gzip
import json
from pathlib import Path
import re
import time
import unicodedata
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen
import xml.etree.ElementTree as ElementTree


SQL_DIRECTORY = Path(__file__).resolve().parents[1]
WIKI_HOSTS = {"warframe.huijiwiki.com", "warframe.huiji.wiki"}
ARTICLE_NAMESPACE = "0"
MEDIAWIKI_QUERY_BATCH = 50
MEDIAWIKI_TIMEOUT_SECONDS = 15
MEDIAWIKI_QUERY_INTERVAL_SECONDS = 0.3
MEDIAWIKI_MAX_RESPONSE_BYTES = 4 * 1024 * 1024
EXCLUDED_NAMESPACES = {
    "blog", "data", "file", "help", "image", "mediawiki", "module", "mw", "project", "property", "special",
    "talk", "template", "user", "user talk", "widget", "warframe中文维基", "使用者", "使用者討論", "博客", "帮助",
    "幫助", "属性", "媒体", "媒體", "文件", "数据", "模塊", "模板", "模块", "特殊", "用戶", "用户", "讨论", "討論",
    "档案", "檔案", "图片", "圖像",
}
TITLE_FORBIDDEN = re.compile(r"[\x00-\x1f\x7f<>\[\]{}|#]")
SEARCH_SEPARATORS = re.compile(r"[\s_\-·•/\\]+")
SQL_LITERAL = r"'((?:[^']|'')*)'"
EXISTING_ROW = re.compile(r"\(\s*'wiki:((?:[^']|'')*)'\s*,\s*'wiki'\s*,\s*" + SQL_LITERAL
                          + r"\s*,\s*" + SQL_LITERAL)


def title_key(title):
    """按 MediaWiki 的空格规则对齐页名与重定向目标。"""
    return " ".join(unicodedata.normalize("NFC", title).replace("_", " ").split())


def query_key(query_name):
    """与 Java 的物品查询规范化保持一致。"""
    return SEARCH_SEPARATORS.sub("", unicodedata.normalize("NFKC", query_name).strip().lower())


def readable_title(title):
    """保留游戏文章名，排除协议地址、站务页和无效路径。"""
    namespace, colon, _ = unicodedata.normalize("NFKC", title).partition(":")
    return (0 < len(title) <= 255 and not TITLE_FORBIDDEN.search(title)
            and not title.startswith(("/", ":")) and "://" not in title
            and all(segment not in {".", ".."} for segment in title.split("/"))
            and (not colon or namespace.strip().lower() not in EXCLUDED_NAMESPACES))


def export_entries(export_file, namespaces):
    """读取 MediaWiki XML 导出的指定命名空间，文章正文不进入导入结果。"""
    open_export = gzip.open if export_file.suffix == ".gz" else Path.open
    with open_export(export_file, "rb") as export_stream:
        export_events = ElementTree.iterparse(export_stream, events=("start", "end"))
        _, root = next(export_events)
        if root.tag.rsplit("}", 1)[-1] != "mediawiki":
            raise ValueError(f"不是 MediaWiki 导出：{export_file}")
        site_confirmed = False
        for event, node in export_events:
            if event != "end":
                continue
            tag = node.tag.rsplit("}", 1)[-1]
            if tag == "siteinfo":
                site_base = urlsplit(node.findtext("{*}base", ""))
                if site_base.scheme not in {"http", "https"} or site_base.hostname not in WIKI_HOSTS:
                    raise ValueError(f"导出不是灰机 Warframe Wiki：{export_file}")
                site_confirmed = True
                root.remove(node)
            elif tag == "page":
                if not site_confirmed:
                    raise ValueError(f"导出缺少有效的 siteinfo：{export_file}")
                if node.findtext("{*}ns") in namespaces:
                    redirect = node.find("{*}redirect")
                    yield node.findtext("{*}title", ""), None if redirect is None else redirect.get("title", "")
                root.remove(node)
        if not site_confirmed:
            raise ValueError(f"导出缺少有效的 siteinfo：{export_file}")


def inventory_entries(inventory_file):
    """读取经核对的目录 TSV，每行是正式页名，或重定向名和正式页名。"""
    with inventory_file.open(encoding="utf-8") as inventory:
        for line_number, line in enumerate(inventory, 1):
            line = line.rstrip("\r\n")
            if not line or line.startswith("#"):
                continue
            columns = line.split("\t")
            if len(columns) > 2:
                raise ValueError(f"页名目录列数无效：{inventory_file}:{line_number}")
            yield columns[0], columns[1] if len(columns) == 2 else None


def valid_api_endpoint(endpoint):
    """约束来源为灰机 Warframe 的公开 HTTPS API。"""
    address = urlsplit(endpoint)
    return (address.scheme == "https" and address.netloc in WIKI_HOSTS
            and address.path == "/api.php" and not address.query and not address.fragment)


def api_query(endpoint, **parameters):
    """读取公开 MediaWiki 元数据。收到错误即结束，避免把不完整目录写入 SQL。"""
    query = urlencode({"action": "query", "format": "json", "formatversion": 2, "maxlag": 5, **parameters})
    request = Request(f"{endpoint}?{query}", headers={
        "User-Agent": "NnmBot-WikiCatalog/1.0 (MediaWiki title index)",
        "Accept": "application/json",
    })
    try:
        with urlopen(request, timeout=MEDIAWIKI_TIMEOUT_SECONDS) as response:
            address = urlsplit(response.geturl())
            if address.scheme != "https" or address.netloc not in WIKI_HOSTS or address.path != "/api.php":
                raise ValueError("灰机 API 请求跳转到了未知地址")
            if response.headers.get_content_type() != "application/json":
                raise ValueError("灰机 API 未返回 JSON")
            data = response.read(MEDIAWIKI_MAX_RESPONSE_BYTES + 1)
            if len(data) > MEDIAWIKI_MAX_RESPONSE_BYTES:
                raise ValueError("灰机 API 单页响应超过允许大小")
    except HTTPError as error:
        raise ValueError(f"灰机 API 返回 HTTP {error.code}，目录尚未完成") from error
    except URLError as error:
        raise ValueError(f"灰机 API 连接失败，目录尚未完成：{error.reason}") from error
    result = json.loads(data)
    if not isinstance(result, dict) or "error" in result or "query" not in result:
        raise ValueError("灰机 API 未返回成功的目录查询")
    time.sleep(MEDIAWIKI_QUERY_INTERVAL_SECONDS)
    return result


def api_pages(endpoint, namespace, redirect_filter):
    """迭代一个命名空间直到 MediaWiki 的续页标识结束。"""
    continuation = {}
    seen = set()
    while True:
        result = api_query(endpoint, list="allpages", apnamespace=namespace, apfilterredir=redirect_filter,
                           aplimit="max", **continuation)
        yield from (page for page in result["query"]["allpages"] if str(page["ns"]) == namespace)
        following = result.get("continue")
        if following is None:
            return
        marker = following.get("apcontinue")
        if not isinstance(marker, str) or marker in seen:
            raise ValueError("灰机 API 续页状态异常，目录尚未完成")
        seen.add(marker)
        continuation = following


def api_entries(endpoint, namespaces):
    """读取指定命名空间的正式页及站内重定向，目录中只保留页名与目标。"""
    metadata = api_query(endpoint, meta="siteinfo", siprop="general|namespaces")["query"]
    site_base = urlsplit(metadata["general"]["base"])
    if site_base.scheme not in {"http", "https"} or site_base.hostname not in WIKI_HOSTS:
        raise ValueError("API 返回的站点身份不是灰机 Warframe Wiki")
    available = metadata["namespaces"]
    if namespaces - available.keys():
        raise ValueError(f"站点缺少指定命名空间：{', '.join(sorted(namespaces - available.keys()))}")

    for namespace in sorted(namespaces, key=int):
        pages = list(api_pages(endpoint, namespace, "nonredirects"))
        redirects = list(api_pages(endpoint, namespace, "redirects"))
        print(f"命名空间 {namespace}：正式页 {len(pages)} 个，重定向页 {len(redirects)} 个")
        yield from ((page["title"], None) for page in pages)
        for offset in range(0, len(redirects), MEDIAWIKI_QUERY_BATCH):
            batch = redirects[offset: offset + MEDIAWIKI_QUERY_BATCH]
            pageids = "|".join(str(page["pageid"]) for page in batch)
            result = api_query(endpoint, prop="info", redirects=1, pageids=pageids)["query"]
            targets = {title_key(row["from"]): row["to"] for row in result.get("redirects", [])}
            for page in batch:
                title = page["title"]
                # 循环、已删除目标和未采集的命名空间统一交给 resolve_title 判定。
                yield title, targets.get(title_key(title), "")


def read_catalog(input_files, read_entries):
    """按页身份去重，拒绝同一页指向几个不同正式页的目录。"""
    catalog = {}
    for input_file in input_files:
        for raw_title, raw_redirect in read_entries(input_file):
            title = title_key(raw_title)
            if not readable_title(title):
                continue
            redirect = title_key(raw_redirect.partition("#")[0]) if raw_redirect is not None else None
            if title in catalog and catalog[title] != redirect:
                raise ValueError(f"同一页存在两个目标：{title}")
            catalog[title] = redirect
    return catalog


def resolve_title(title, catalog):
    """解析站内重定向链，循环和目录缺失的目标无可用页名。"""
    visited = set()
    while title in catalog and title not in visited:
        redirect = catalog[title]
        if redirect is None:
            return title
        visited.add(title)
        title = redirect
    return None


def existing_rows():
    """收集初始化和待执行增量中的 Wiki 键及查询关系。"""
    files = [SQL_DIRECTORY / "init.sql", SQL_DIRECTORY / "community.sql", *sorted(SQL_DIRECTORY.glob("[0-9][0-9]_*.sql"))]
    existing_by_key, existing_pairs = {}, set()
    for sql_file in files:
        for key, target, query in EXISTING_ROW.findall(sql_file.read_text(encoding="utf-8")):
            key, target, query = (literal.replace("''", "'") for literal in (key, target, query))
            existing_by_key.setdefault(key, set()).add((query, target))
            existing_pairs.add((query_key(query), title_key(target)))
    return existing_by_key, existing_pairs


def sql_literal(value):
    """在 PostgreSQL 中保留页名中的单引号。"""
    return "'" + value.replace("'", "''") + "'"


def write_rows(output, rows, conflict_clause, table_alias=""):
    """将查找词和 Wiki 目标写入现有社区术语表。"""
    output.write(f"INSERT INTO nnmbot.wf_community_term{table_alias} "
                 "(record_key, term_group, english_text, chinese_text, updated_at, version) VALUES\n")
    output.write(",\n".join(f"    ({sql_literal('wiki:' + title)}, 'wiki', {sql_literal(target)}, "
                            f"{sql_literal(title)}, CURRENT_TIMESTAMP, 0)" for title, target in rows))
    output.write(f"\nON CONFLICT (record_key) {conflict_clause};\n\n")


def main():
    """生成编号增量，添加缺项并把已证实的旧自映射改为正式页。"""
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--export", type=Path, nargs="+", help="MediaWiki Special:Export 的 XML 或 XML.gz")
    source.add_argument("--inventory", type=Path, nargs="+", help="已核对的页名 TSV")
    source.add_argument("--api", help="可访问的灰机 Warframe MediaWiki HTTPS API 地址")
    parser.add_argument("--namespace", action="append", help="需导入的导出/API 命名空间编号，可重复指定，默认 0")
    parser.add_argument("--source", required=True, help="写入 SQL 注释的目录来源及覆盖说明")
    parser.add_argument("--output", required=True, type=Path, help="新编号 SQL 路径")
    arguments = parser.parse_args()
    if arguments.inventory and arguments.namespace:
        parser.error("--namespace 仅适用于 --export 或 --api")
    namespaces = set(arguments.namespace or [ARTICLE_NAMESPACE])
    if not all(re.fullmatch(r"0|[1-9][0-9]*", namespace) for namespace in namespaces):
        parser.error("--namespace 必须是非负整数")
    try:
        if arguments.api:
            if not valid_api_endpoint(arguments.api):
                parser.error("--api 必须是灰机 Warframe 的 HTTPS /api.php 地址")
            catalog = read_catalog([arguments.api], lambda endpoint: api_entries(endpoint, namespaces))
        elif arguments.export:
            catalog = read_catalog(arguments.export, lambda export_file: export_entries(export_file, namespaces))
        else:
            catalog = read_catalog(arguments.inventory, inventory_entries)
    except (ValueError, KeyError, TypeError) as error:
        parser.error(str(error))
    existing_by_key, existing_pairs = existing_rows()
    rows = []
    corrected_redirects = []
    unresolved_redirects = 0
    for title in sorted(catalog, key=lambda name: (query_key(name), name)):
        target = resolve_title(title, catalog)
        if target is None:
            unresolved_redirects += 1
            continue
        pair = query_key(title), target
        if pair in existing_pairs:
            continue
        registered = existing_by_key.get(title)
        if registered is not None:
            # 旧目录可能把重定向当正式页。保留任何已有的非自映射。
            if title != target and registered == {(title, title)}:
                corrected_redirects.append((title, target))
                existing_pairs.add(pair)
            continue
        existing_pairs.add(pair)
        rows.append((title, target))

    if not rows and not corrected_redirects:
        parser.error("该目录没有新增可用映射")
    with arguments.output.open("x", encoding="utf-8") as output:
        output.write("-- 已有开发库手工增量：导入核对后的灰机 Warframe Wiki 目录。\n")
        for description_line in arguments.source.splitlines():
            output.write("-- " + description_line + "\n")
        output.write("-- 同键保留已有人工映射，便于重复执行。\nBEGIN;\nSET LOCAL standard_conforming_strings = on;\n\n")
        if rows:
            write_rows(output, rows, "DO NOTHING")
        if corrected_redirects:
            output.write("-- 仅在数据库仍使用旧自映射时改为核实的重定向目标。\n")
            write_rows(output, corrected_redirects, """DO UPDATE
SET english_text = EXCLUDED.english_text, updated_at = CURRENT_TIMESTAMP, version = term.version + 1
WHERE term.term_group = EXCLUDED.term_group
    AND term.chinese_text = EXCLUDED.chinese_text
    AND term.english_text = EXCLUDED.chinese_text
    AND term.english_text IS DISTINCT FROM EXCLUDED.english_text""", " AS term")
        output.write("COMMIT;\n")
    print(f"目录 {len(catalog)} 项，新增 {len(rows)} 条映射，修正 {len(corrected_redirects)} 条旧重定向，"
          f"跳过 {unresolved_redirects} 条未解析重定向")


if __name__ == "__main__":
    main()
