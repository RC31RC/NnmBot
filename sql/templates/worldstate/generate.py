"""为已声明的命令场景生成世界状态风格主题。"""

from pathlib import Path

from material.generate import CSS as SHARED_CSS, SCENES
from theme_sql import statements as theme_statements

WORLD_STATE_CSS = Path(__file__).with_name('card.css').read_text(encoding='utf-8').strip()


def document(card_scene):
    """在已有场景语义和图片资源之上应用新的静态样式。"""
    css = f'@layer scene {{\n{SHARED_CSS}\n{card_scene.style}\n}}\n\n{WORLD_STATE_CSS}'
    return card_scene.html('worldstate', css)


def statements(scene_keys, previous_documents=None):
    """安装世界状态主题或刷新已安装的内置模板。"""
    documents = {key: (SCENES[key].title, document(SCENES[key])) for key in scene_keys}
    return theme_statements('worldstate', '世界状态风格', '青绿色渐变、浅色分组和突出数据的静态命令卡片',
                            documents, previous_documents)
