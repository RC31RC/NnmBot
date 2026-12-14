"""为已声明的命令场景生成 Apple 风格主题。"""

from pathlib import Path

from material.generate import CSS as SHARED_CSS, SCENES
from theme_sql import statements as theme_statements

APPLE_CSS = Path(__file__).with_name('card.css').read_text(encoding='utf-8').strip()


def document(card_scene):
    """保留场景的字段与表格结构，由 Apple 样式负责视觉层级和布局。"""
    css = f'@layer scene {{\n{SHARED_CSS}\n{card_scene.style}\n}}\n\n{APPLE_CSS}'
    return card_scene.html('apple', css)


def statements(scene_keys, previous_documents=None):
    """安装 Apple 主题或刷新已安装的内置模板。"""
    documents = {key: (SCENES[key].title, document(SCENES[key])) for key in scene_keys}
    return theme_statements('apple', 'Apple 风格', '浅色画布、大标题和白底分组，适合群聊阅读', documents,
                            previous_documents)
